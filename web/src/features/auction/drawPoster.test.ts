import { afterEach, expect, it, vi } from 'vitest';
import { buildDrawPosterCanvas, downloadDrawPoster } from './drawPoster';

afterEach(() => {
  vi.restoreAllMocks();
});

it('renders a branded poster canvas and triggers PNG download', () => {
  const ctx = {
    fillStyle: '',
    font: '',
    textAlign: '',
    fillRect: vi.fn(),
    fillText: vi.fn(),
  };
  vi.spyOn(HTMLCanvasElement.prototype, 'getContext').mockReturnValue(ctx as unknown as CanvasRenderingContext2D);
  vi.spyOn(HTMLCanvasElement.prototype, 'toDataURL').mockReturnValue('data:image/png;base64,abc');
  const clickSpy = vi.spyOn(HTMLAnchorElement.prototype, 'click').mockImplementation(() => {});

  const canvas = buildDrawPosterCanvas('Summer Cup', [
    { owner: 'Arjun', teamName: 'Kings', captainName: 'Virat' },
  ]);
  expect(canvas.width).toBe(1080);
  expect(ctx.fillText).toHaveBeenCalledWith('Summer Cup', 540, 184);
  expect(ctx.fillText).toHaveBeenCalledWith('Kings', 104, 312);

  downloadDrawPoster('Summer Cup', [{ owner: 'Arjun', teamName: 'Kings', captainName: 'Virat' }]);
  expect(clickSpy).toHaveBeenCalledTimes(1);
});
