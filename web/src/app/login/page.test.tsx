import React from 'react';
import { act, cleanup, fireEvent, render, screen } from '@testing-library/react';
import { afterEach, beforeEach, describe, expect, it, vi } from 'vitest';
import { ApiError } from '@/lib/api/client';
import LoginPage from './page';

const login = vi.hoisted(() => vi.fn());

vi.mock('next/navigation', () => ({
  useRouter: () => ({ replace: vi.fn() }),
  useSearchParams: () => new URLSearchParams(),
}));
vi.mock('next/image', () => ({ default: () => null }));
vi.mock('@/features/auth/auth-context', () => ({
  getDefaultRouteForRole: () => '/',
  useAuth: () => ({ user: null, isHydrated: true, login, registrar: vi.fn() }),
}));

async function tentar(email: string) {
  fireEvent.change(screen.getByLabelText('E-mail'), { target: { value: email } });
  fireEvent.change(screen.getByLabelText('Senha'), { target: { value: 'SenhaErrada1' } });
  await act(async () => {
    fireEvent.submit(screen.getByLabelText('Senha').closest('form')!);
  });
}

describe('LoginPage: tentativas sem sucesso', () => {
  beforeEach(() => {
    vi.useFakeTimers();
    login.mockReset();
  });
  afterEach(() => {
    cleanup();
    vi.useRealTimers();
  });

  it('destaca a recuperação de senha a partir do 3º erro no mesmo e-mail', async () => {
    login.mockRejectedValue(new ApiError('Credenciais inválidas', 401));
    render(<LoginPage />);

    await tentar('ana@ex.com');
    await tentar('ana@ex.com');
    expect(screen.queryByRole('link', { name: 'Criar uma nova senha' })).toBeNull();

    await tentar('ana@ex.com');
    expect(screen.getByRole('link', { name: 'Criar uma nova senha' }).getAttribute('href')).toBe(
      '/esqueci-senha',
    );
  });

  it('mostra o tempo restante, libera ao final e não prende outro e-mail', async () => {
    login.mockRejectedValue(
      new ApiError('Aguarde', 429, {
        type: 'https://barber.dev/errors/login-throttled',
        retryAfterSeconds: 30,
      }),
    );
    render(<LoginPage />);
    await tentar('ana@ex.com');

    const botao = screen.getByRole<HTMLButtonElement>('button', { name: 'Tente de novo em 0:30' });
    expect(botao.disabled).toBe(true);

    fireEvent.change(screen.getByLabelText('E-mail'), { target: { value: 'bia@ex.com' } });
    expect(screen.getByRole<HTMLButtonElement>('button', { name: 'Entrar' }).disabled).toBe(false);
    fireEvent.change(screen.getByLabelText('E-mail'), { target: { value: 'ana@ex.com' } });

    act(() => vi.advanceTimersByTime(10_000));
    expect(screen.getByRole('button', { name: 'Tente de novo em 0:20' })).toBeTruthy();

    act(() => vi.advanceTimersByTime(20_000));
    expect(screen.getByRole<HTMLButtonElement>('button', { name: 'Entrar' }).disabled).toBe(false);
  });
});
