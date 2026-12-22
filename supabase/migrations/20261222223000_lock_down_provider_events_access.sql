-- Keep provider webhook event records inaccessible to client roles.
-- The table is reserved for trusted backend processing only.

ALTER TABLE public.provider_events ENABLE ROW LEVEL SECURITY;

REVOKE ALL ON TABLE public.provider_events FROM PUBLIC, anon, authenticated;
GRANT SELECT, INSERT, UPDATE ON TABLE public.provider_events TO service_role;

DROP POLICY IF EXISTS provider_events_service_role_access
  ON public.provider_events;

CREATE POLICY provider_events_service_role_access
  ON public.provider_events
  FOR ALL
  TO service_role
  USING (true)
  WITH CHECK (true);
