# SYNC_STRATEGY
Room supports responsive local reads and offline state; Supabase is cloud persistence.
Use UUIDs, updated_at, pending-write queue, bounded exponential retries and idempotency IDs. Resolve conflicts explicitly. Store binary assets in Storage and metadata/ownership in PostgreSQL.
