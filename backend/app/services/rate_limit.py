import time
from collections import defaultdict, deque


class InMemoryRateLimiter:
    """Rate limiter en memoria por ventana deslizante."""

    def __init__(self, max_requests: int = 10, window_seconds: int = 300) -> None:
        self.max_requests = max_requests
        self.window_seconds = window_seconds
        self._hits: dict[str, deque[float]] = defaultdict(deque)

    def check_and_hit(self, key: str, now: float | None = None) -> bool:
        current = now if now is not None else time.monotonic()
        cutoff = current - self.window_seconds
        bucket = self._hits[key]
        while bucket and bucket[0] <= cutoff:
            bucket.popleft()
        if len(bucket) >= self.max_requests:
            return False
        bucket.append(current)
        return True

    def reset(self) -> None:
        self._hits.clear()


join_rate_limiter = InMemoryRateLimiter(max_requests=10, window_seconds=300)
