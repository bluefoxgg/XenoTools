# Sharding Production Runbook

## Preconditions

1. Set environment:
   - `SHARDING_ENABLED=true`
   - `CLUSTER_ID=<cluster name>`
   - `SHARD_TOTAL=<total>`
   - Optional local range: `SHARD_MIN_ID`, `SHARD_MAX_ID`
2. Ensure MySQL schema is reachable and bot can create/alter tables.
3. Confirm owner has access to `/ownership shard_status`.

## Rollout Sequence

1. Deploy to staging with `SHARD_TOTAL=2`.
2. Verify:
   - `/ownership shard_status`
   - `/ownership counter_queue_status`
   - reminder delivery uniqueness
3. Deploy production canary (small shard range).
4. Observe for at least 30 minutes:
   - queue pending growth
   - reminder duplicate reports
   - shard reconnect noise
5. Roll forward to full shard range.

## Rollback

1. Disable sharding:
   - `SHARDING_ENABLED=false`
2. Restart runtime.
3. Verify with owner commands:
   - `/ownership shard_status` should show single runtime shard
   - `/ownership counter_queue_status` pending should drain normally

## Operational Commands

1. `/ownership shard_status`
2. `/ownership shard_status_detail shard_id:<id>`
3. `/ownership shard_reconnect shard_id:<id>`
4. `/ownership counter_worker_pause`
5. `/ownership counter_worker_resume`

## Acceptance Checklist

1. No duplicate reminders after multi-worker restarts.
2. Counter queue does not churn on non-owned shards.
3. Command upsert runs only once per deployment wave.
4. Runtime heartbeats are visible in `bot_runtime_workers`.
