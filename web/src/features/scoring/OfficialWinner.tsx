import { useQuery } from '@tanstack/react-query';
import { api, type PublicFixturesView } from '../../api';

export function OfficialWinner({ code, matchId }: { code: string; matchId: string }) {
  const fixtures = useQuery({
    queryKey: ['public-fixtures', code],
    queryFn: () => api<PublicFixturesView>(`/api/v1/viewer/${encodeURIComponent(code)}/fixtures`),
    staleTime: 0,
  });
  const match = fixtures.data?.matches?.find(m => m.id === matchId);
  return match?.status === 'OFFICIAL' && match.winnerTeam
    ? <p className="official-result" role="status">{match.winnerTeam.name} won</p>
    : null;
}
