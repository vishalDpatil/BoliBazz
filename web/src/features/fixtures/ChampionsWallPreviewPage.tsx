import { BrandMark } from '../../shared/ui/components';
import { ChampionsWall } from './ChampionsWall';
import { championsWallPreviewMatch } from './ChampionsWallPreviewData';

const previewTeams = [
  { name: 'Rising Stars', shortCode: 'RIS', logoUrl: null },
  { name: 'Metro Kings', shortCode: 'MK', logoUrl: null },
];

export function ChampionsWallPreviewPage() {
  return (
    <>
      <header className="topbar"><div className="inner"><BrandMark /></div></header>
      <main className="page">
        <div className="eyebrow">Component preview</div>
        <h1>Champions Wall</h1>
        <p className="muted">Development preview using sample Final-result data.</p>
        <ChampionsWall matches={[championsWallPreviewMatch]} teams={previewTeams} />
      </main>
    </>
  );
}
