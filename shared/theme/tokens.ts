/**
 * Design Tokens — Tenório's Barbearia
 * Fonte única de verdade para Web (Next.js / Tailwind) e Mobile (React Native).
 *
 * Contraste ajustado para atender WCAG 2.2 AA (>= 4.5:1 em textos normais sobre superfícies escuras)
 * e alvos de toque mínimos de 44px para uso com uma mão no celular.
 */

export const colors = {
  // Superfícies escuras
  bgBase: '#080A0F',
  bgSurface: '#0E131F',
  bgCard: '#141C2E',
  bgCardHover: '#1C2740',

  // Bordas
  borderSubtle: '#1E293B',
  borderHover: '#334155',
  borderFocus: '#38BDF8',

  // Identidade / Ação principal
  primary: '#2563EB',
  primaryHover: '#1D4ED8',
  primaryText: '#FFFFFF',
  accent: '#38BDF8',
  accentTextOnDark: '#7DD3FC',
  accentTextOnAccent: '#050A14',

  // Tipografia (WCAG AA sobre #0E131F / #141C2E)
  textMain: '#F8FAFC',
  textMuted: '#CBD5E1', // ~10.8:1 sobre #141C2E
  textSubtle: '#94A3B8', // ~5.6:1 sobre #141C2E (substitui #64748b que falhava no contraste)

  // Feedback semântico (sempre combinado com ícone ou texto, nunca só cor)
  success: '#10B981',
  successText: '#34D399',
  successBg: 'rgba(16, 185, 129, 0.14)',

  warning: '#F59E0B',
  warningText: '#FBBF24',
  warningBg: 'rgba(245, 158, 11, 0.14)',

  danger: '#EF4444',
  /** Fundo sólido para texto branco (botões de perigo): red-600, contraste 4.83:1 (WCAG AA). */
  dangerSolid: '#DC2626',
  dangerText: '#F87171',
  dangerBg: 'rgba(239, 68, 68, 0.14)',
} as const;

export const spacing = {
  xs: 4,
  sm: 8,
  md: 12,
  lg: 16,
  xl: 24,
  '2xl': 32,
  '3xl': 48,
} as const;

export const radius = {
  xs: 6,
  sm: 10,
  md: 14,
  lg: 20,
  full: 9999,
} as const;

export const layout = {
  minTouchTarget: 44, // WCAG 2.2 / Apple HIG / Material minimum touch target
  maxContentWidth: 1200,
} as const;

export const typography = {
  fontFamilySans: 'Plus Jakarta Sans',
  sizes: {
    xs: 12,
    sm: 14,
    base: 16,
    lg: 18,
    xl: 20,
    '2xl': 24,
    '3xl': 32,
  },
} as const;
