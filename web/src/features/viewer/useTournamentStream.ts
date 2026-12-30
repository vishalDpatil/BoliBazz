import { useEffect, useState } from 'react';
import { useQueryClient } from '@tanstack/react-query';

export type StreamStatus = 'connecting' | 'live' | 'reconnecting';

/**
 * C-55 / E-46: subscribes to the public SSE stream for {@code code}, invalidates affected TanStack Query caches
 * on every committed event, and surfaces connection state ("Reconnecting...") if the stream drops.
 */
export function useTournamentStream(code: string | undefined, tournamentId?: string): StreamStatus {
  const qc = useQueryClient();
  const [status, setStatus] = useState<StreamStatus>('connecting');

  useEffect(() => {
    if (!code || typeof EventSource === 'undefined') return;
    const encoded = encodeURIComponent(code);
    const es = new EventSource(`/api/v1/viewer/${encoded}/stream`);

    const invalidateAll = (matchId?: string | null) => {
      qc.invalidateQueries({ queryKey: ['viewer', code] });
      qc.invalidateQueries({ queryKey: ['public-fixtures', code] });
      qc.invalidateQueries({ queryKey: ['public-standings', code] });
      qc.invalidateQueries({ queryKey: ['public-standings-detail', code] });
      qc.invalidateQueries({ queryKey: ['public-outlook', code] });
      qc.invalidateQueries({ queryKey: ['public-leaderboards', code] });
      qc.invalidateQueries({ queryKey: ['public-squads', code] });
      qc.invalidateQueries({ queryKey: ['public-auction', code] });
      qc.invalidateQueries({ queryKey: ['scorer-fixtures'] });
      qc.invalidateQueries({ queryKey: ['scorer-me'] });
      // Organizer + scorer live-scoring and correction screens (prefix match; only mounted queries refetch).
      qc.invalidateQueries({ queryKey: ['scoring'] });
      qc.invalidateQueries({ queryKey: ['deliveries'] });
      if (tournamentId) {
        qc.invalidateQueries({ queryKey: ['tournament', tournamentId] });
        qc.invalidateQueries({ queryKey: ['fixtures', tournamentId] });
        qc.invalidateQueries({ queryKey: ['standings-detail', tournamentId] });
        qc.invalidateQueries({ queryKey: ['outlook', tournamentId] });
        qc.invalidateQueries({ queryKey: ['leaderboards', tournamentId] });
        qc.invalidateQueries({ queryKey: ['squads', tournamentId] });
        qc.invalidateQueries({ queryKey: ['auction', tournamentId] });
        qc.invalidateQueries({ queryKey: ['access', tournamentId] });
        qc.invalidateQueries({ queryKey: ['progress', tournamentId] });
        qc.invalidateQueries({ queryKey: ['applicants', tournamentId] });
        qc.invalidateQueries({ queryKey: ['pool', tournamentId] });
      }
      if (matchId) {
        const base = `/api/v1/viewer/${encoded}/matches/${matchId}/scoring`;
        qc.invalidateQueries({ queryKey: ['public-scoring', base] });
        qc.invalidateQueries({ queryKey: ['public-scoring', code, matchId] });
        qc.invalidateQueries({ queryKey: ['public-deliveries', base] });
      }
    };

    es.addEventListener('CONNECTED', () => setStatus('live'));
    es.addEventListener('SNAPSHOT_REQUIRED', () => {
      setStatus('live');
      invalidateAll();
    });
    es.addEventListener('TOURNAMENT_EVENT', (evt) => {
      setStatus('live');
      try {
        const parsed = JSON.parse((evt as MessageEvent).data) as { matchId?: string | null };
        invalidateAll(parsed.matchId);
      } catch {
        invalidateAll();
      }
    });
    es.onerror = () => {
      setStatus('reconnecting');
    };

    return () => {
      es.close();
    };
  }, [code, tournamentId, qc]);

  return status;
}
