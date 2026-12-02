package messenger.backend.dtos.linksafety;

import java.time.Duration;
import java.util.Objects;
import java.util.Set;

public record LinkCheckResult(
        LinkCheckStatus status,
        Set<String> threatTypes,
        Duration cacheDuration
) {
    public LinkCheckResult {
        Objects.requireNonNull(status);
        Objects.requireNonNull(cacheDuration);
        threatTypes = Set.copyOf(threatTypes);

        if (cacheDuration.isNegative()) {
            throw new IllegalArgumentException("Cache duration must not be negative");
        }
    }

    public static LinkCheckResult noThreatsFound(Duration cacheDuration) {
        return new LinkCheckResult(
                LinkCheckStatus.NO_THREATS_FOUND,
                Set.of(),
                cacheDuration
        );
    }

    public static LinkCheckResult threatFound(Set<String> threatTypes, Duration cacheDuration) {
        if (threatTypes.isEmpty()) {
            throw new IllegalArgumentException("Threat types must not be empty");
        }

        return new LinkCheckResult(
                LinkCheckStatus.THREAT_FOUND,
                threatTypes,
                cacheDuration
        );
    }

    public static LinkCheckResult unavailable() {
        return new LinkCheckResult(
                LinkCheckStatus.UNAVAILABLE,
                Set.of(),
                Duration.ZERO
        );
    }
}