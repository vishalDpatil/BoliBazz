import { fireEvent, render, screen } from '@testing-library/react';
import { expect, it, vi } from 'vitest';
import { ChitthiDraw } from './ChitthiDraw';

it('draws each owner, team and captain once and waits for review', () => {
  const review = vi.fn();
  render(<ChitthiDraw teams={[{ teamId: '1', teamName: 'Kings' }, { teamId: '2', teamName: 'Titans' }]}
    players={[{ id: 'a', name: 'Sam' }, { id: 'b', name: 'Ron' }]} review={review} />);
  fireEvent.click(screen.getByText(/Chitthi draw/));
  fireEvent.change(screen.getByLabelText(/Owner names/), { target: { value: 'Ali\nAli\nRaj' } });
  const draw = screen.getByText('Draw next');
  fireEvent.click(draw);
  fireEvent.click(draw);
  expect(draw).toBeDisabled();
  for (const name of ['Ali', 'Raj', 'Kings', 'Titans', 'Sam', 'Ron']) {
    expect(screen.getAllByRole('listitem').filter(row => row.textContent?.includes(name))).toHaveLength(1);
  }
  expect(review).not.toHaveBeenCalled();
  fireEvent.click(screen.getAllByText('Review captain')[0]);
  expect(review).toHaveBeenCalledOnce();
  fireEvent.click(screen.getByText('Reset preview'));
  expect(draw).toBeEnabled();
});
