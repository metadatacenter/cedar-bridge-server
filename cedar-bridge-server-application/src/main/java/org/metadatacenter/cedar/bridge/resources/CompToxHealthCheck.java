package org.metadatacenter.cedar.bridge.resources;

import com.codahale.metrics.health.HealthCheck;

/**
 * Reports the CompTox registry's condition without failing the server for it.
 *
 * <p>This check used to return unhealthy whenever the registry was unloaded, which made an EPA
 * outage indistinguishable from a broken bridge. Three things are wrong with that here:
 *
 * <ul>
 *   <li>CompTox is one of eight resources this server exposes. DataCite, DOI, NIH Grant, ORCID,
 *       PubMed, ROR and RRID are unaffected by it, so failing the whole server misreports seven
 *       working capabilities as broken.</li>
 *   <li>The degradation is not silent.
 *       {@link org.metadatacenter.cedar.bridge.resources.extauth.ExternalAuthorityResource} already
 *       answers every PFAS request with a 503 and a {@code Retry-After} while the registry is
 *       unloaded, so no caller is misled and there is nothing for a health check to guard
 *       against.</li>
 *   <li>{@link SubstanceRegistryLoader} retries forever. The failure condition therefore means "a
 *       third party is down and we will keep trying", which is a statement about EPA rather than
 *       about this instance, and no action taken here can clear it.</li>
 * </ul>
 *
 * <p>The cost was concrete: {@code cedar-services.sh health} exits non-zero unless every check
 * passes, and the runbook gates deploys on it, so an EPA outage blocked our own deploy
 * verification. It also forced the runbook to document "bridge reads UNHEALTHY at first, this is
 * normal" — an instruction to ignore red on this service, which is how a real bridge fault would be
 * missed.
 *
 * <p>Contrast {@code TerminologyServerHealthCheck}, which is right to report unhealthy on the same
 * kind of trigger: the ontology catalogue is that server's entire job, so nothing useful remains
 * without it, and its degraded mode was silently serving a partial catalogue. Neither holds here.
 *
 * <p>So the condition is reported in the message, where monitoring and operators can still see it,
 * and the result stays healthy. If this should ever page someone, that belongs on a metric or a
 * separate non-gating endpoint, not on the binary that gates deploys.
 *
 * <p>The result's {@code ready} detail says whether PFAS lookups can be served, separately from the
 * health of the process. {@code servedFrom} is {@code live}, {@code cache} or {@code none}, and
 * {@code retrievedAt} dates what is served.
 */
public class CompToxHealthCheck extends HealthCheck {
  private final SubstanceRegistry registry;

  public CompToxHealthCheck(SubstanceRegistry registry) {
    this.registry = registry;
  }

  @Override
  protected Result check() {
    return resultFor(registry.getLoadStatus(), System.currentTimeMillis());
  }

  /**
   * The result for a given status. Separated from {@link #check()} so the rule that matters — that
   * no registry state produces an unhealthy result — can be asserted without a clock, a
   * configuration or a live registry.
   */
  static Result resultFor(SubstanceRegistry.LoadStatus status, long nowMs) {
    ResultBuilder result = Result.builder().healthy().withMessage(describe(status, nowMs))
        .withDetail("ready", status.loaded())
        .withDetail("servedFrom", !status.loaded() ? "none" : status.fromCache() ? "cache" : "live");
    if (status.retrievedAt() != null) {
      result.withDetail("retrievedAt", status.retrievedAt().toString());
    }
    return result.build();
  }

  /** The health message for a given status. */
  static String describe(SubstanceRegistry.LoadStatus status, long nowMs) {
    StringBuilder sb = new StringBuilder();
    if (!status.loaded()) {
      sb.append("CompTox registry not loaded, so PFAS lookups return 503");
      describeAttempts(sb, status, nowMs);
    } else {
      sb.append("CompTox registry loaded: ").append(status.substanceCount()).append(" substances");
      if (status.fromCache()) {
        sb.append(" from the cache, retrieved at ").append(status.retrievedAt());
        describeAttempts(sb, status, nowMs);
      }
    }
    if (status.cacheError() != null) {
      sb.append(". Cache ").append(status.cacheError());
    }
    return sb.toString();
  }

  /** How the attempts to load from the EPA have gone, and when the next one is due. */
  private static void describeAttempts(StringBuilder sb, SubstanceRegistry.LoadStatus status, long nowMs) {
    if (status.failedAttempts() > 0) {
      sb.append("; ").append(status.failedAttempts())
          .append(status.failedAttempts() == 1 ? " failed attempt" : " consecutive failed attempts");
      if (status.lastError() != null) {
        sb.append(", last error: ").append(status.lastError());
      }
    } else {
      sb.append("; still loading from the EPA CTX API");
    }
    if (status.failedAttempts() > 0) {
      if (status.waitingToRetry(nowMs)) {
        status.retryAfterSeconds(nowMs).ifPresent(seconds -> sb.append(". Retrying in ").append(seconds).append("s"));
      } else {
        sb.append(". A retry is in progress");
      }
    }
  }
}
