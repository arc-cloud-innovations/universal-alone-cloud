"""
ALONE — Enterprise Distributed Event Bus & Redis Pub/Sub Backplane
Enables multi-instance horizontal scaling for WebSockets, state machines, and real-time event streaming.
"""

import os
import json
import asyncio
from typing import Optional, Callable, Dict, Any
from app.utils.logger import get_logger

logger = get_logger("ipc.distributed_event_bus")


class DistributedEventBus:
    """Pub/Sub adapter providing distributed message distribution across backend cluster nodes."""

    CHANNEL_NAME = "alone:cluster_events"

    def __init__(self, redis_url: Optional[str] = None):
        self.redis_url = redis_url or os.getenv("REDIS_URL", "redis://localhost:6379/0")
        self._redis = None
        self._pubsub = None
        self._listen_task: Optional[asyncio.Task] = None
        self._local_subscribers: Dict[str, list] = {}
        self.is_connected = False

    async def connect(self) -> bool:
        """Attempts to connect to Redis for distributed cluster broadcasting."""
        try:
            import redis.asyncio as aioredis
            self._redis = aioredis.from_url(
                self.redis_url,
                encoding="utf-8",
                decode_responses=True,
                socket_timeout=3.0
            )
            await self._redis.ping()
            self.is_connected = True
            logger.info(f"Connected to Redis cluster bus at {self.redis_url}")

            # Start subscriber background task
            self._pubsub = self._redis.pubsub()
            await self._pubsub.subscribe(self.CHANNEL_NAME)
            self._listen_task = asyncio.create_task(self._listen_loop())
            return True
        except Exception as e:
            logger.warning(f"Redis not available ({e}). Operating in standalone local event bus mode.")
            self.is_connected = False
            return False

    async def publish(self, event_type: str, payload: Dict[str, Any]) -> None:
        """Publishes event to Redis cluster if connected, or dispatches locally."""
        message = json.dumps({"event": event_type, "payload": payload})
        if self.is_connected and self._redis:
            try:
                await self._redis.publish(self.CHANNEL_NAME, message)
                return
            except Exception as e:
                logger.error(f"Failed to publish to Redis cluster: {e}. Falling back to local dispatch.")

        # Local dispatch fallback
        await self._dispatch_locally(event_type, payload)

    async def _listen_loop(self):
        """Listens for cluster messages and fans out to local subscribers."""
        try:
            async for msg in self._pubsub.listen():
                if msg["type"] == "message":
                    try:
                        data = json.loads(msg["data"])
                        evt = data.get("event")
                        pay = data.get("payload", {})
                        await self._dispatch_locally(evt, pay)
                    except Exception as parse_err:
                        logger.error(f"Error parsing cluster message: {parse_err}")
        except asyncio.CancelledError:
            pass
        except Exception as e:
            logger.error(f"Redis listener loop interrupted: {e}")

    async def _dispatch_locally(self, event_type: str, payload: Dict[str, Any]):
        subscribers = self._local_subscribers.get(event_type, [])
        for handler in subscribers:
            try:
                if asyncio.iscoroutinefunction(handler):
                    await handler(**payload)
                else:
                    handler(**payload)
            except Exception as h_err:
                logger.error(f"Handler error for event {event_type}: {h_err}")

    def subscribe(self, event_type: str, handler: Callable):
        if event_type not in self._local_subscribers:
            self._local_subscribers[event_type] = []
        self._local_subscribers[event_type].append(handler)

    async def close(self):
        if self._listen_task:
            self._listen_task.cancel()
        if self._pubsub:
            await self._pubsub.unsubscribe(self.CHANNEL_NAME)
        if self._redis:
            await self._redis.close()
        self.is_connected = False


distributed_event_bus = DistributedEventBus()
