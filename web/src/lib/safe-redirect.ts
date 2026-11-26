/**
 * Valida o destino pós-login vindo de `?next=` contra redirecionamento aberto (open redirect).
 *
 * Não basta checar o texto (`startsWith('/')`, `//`, `\`): navegadores descartam tabs/quebras de linha
 * em URLs, então `/\t/evil.com` vira `//evil.com` (outro domínio). Por isso o destino é resolvido com o
 * mesmo parser de URL do navegador e só é aceito se continuar na MESMA origem.
 *
 * @returns caminho interno seguro (pathname + search + hash) ou `null` se o destino for inválido.
 */
export function resolverDestinoInterno(nextParam: string | null | undefined, origin: string): string | null {
  if (!nextParam) return null;
  // Caracteres de controle (inclui \t, \n, \r) e barra invertida nunca aparecem num caminho legítimo do app.
  if (/[\u0000-\u001F\u007F\\]/.test(nextParam)) return null;
  if (!nextParam.startsWith('/') || nextParam.startsWith('//')) return null;

  let url: URL;
  try {
    url = new URL(nextParam, origin);
  } catch {
    return null;
  }
  if (url.origin !== new URL(origin).origin) return null;

  const destino = `${url.pathname}${url.search}${url.hash}`;
  // Após normalização (ex.: "/.//evil.com"), um caminho iniciado por "//" seria protocol-relative.
  if (destino.startsWith('//')) return null;
  if (url.pathname === '/login' || url.pathname.startsWith('/login/')) return null;
  return destino;
}
