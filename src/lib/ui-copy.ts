/** First-pass UI localization for the tab bar and Settings. */
const en = {
  split: 'Split',
  rejoin: 'Rejoin',
  history: 'History',
  settings: 'Settings',
  personalize: 'Make it yours',
  studio: 'THEME STUDIO',
  accent: 'Accent',
  accentHint: 'Applies instantly across the app',
  accentLabel: '{name} accent',
  appearance: 'Appearance',
  auto: 'Auto',
  dark: 'Dark',
  light: 'Light',
  glass: 'Glass intensity',
  glassHint: 'Blur strength on cards and the tab bar',
  off: 'Off',
  soft: 'Soft',
  full: 'Full',
  animations: 'Animations',
  animationsHint: 'Reduce or freeze motion; the OS setting caps this too',
  reduced: 'Reduced',
  defaults: 'DEFAULTS',
  fingerprint: 'SHA-256 fingerprint',
  fingerprintHint: 'Pre-enabled on every new split — verifiable rejoins by default',
  about: 'ABOUT',
} satisfies Record<string, string>;

const es: Record<keyof typeof en, string> = {
  split: 'Dividir',
  rejoin: 'Unir',
  history: 'Historial',
  settings: 'Ajustes',
  personalize: 'Personaliza la app',
  studio: 'ESTILO VISUAL',
  accent: 'Color de acento',
  accentHint: 'Se aplica al instante en toda la app',
  accentLabel: 'Color de acento: {name}',
  appearance: 'Apariencia',
  auto: 'Auto',
  dark: 'Oscuro',
  light: 'Claro',
  glass: 'Intensidad del cristal',
  glassHint: 'Desenfoque de las tarjetas y la barra de pestañas',
  off: 'No',
  soft: 'Suave',
  full: 'Total',
  animations: 'Animaciones',
  animationsHint: 'Limita o detén las animaciones; el sistema también puede limitarlas',
  reduced: 'Reducidas',
  defaults: 'VALORES PREDETERMINADOS',
  fingerprint: 'Huella SHA-256',
  fingerprintHint: 'Activada para cada división nueva, para poder verificar la unión',
  about: 'ACERCA DE',
};

const tabKeys: Readonly<Partial<Record<string, keyof typeof en>>> = {
  index: 'split',
  merge: 'rejoin',
  history: 'history',
  settings: 'settings',
};

export function deviceLocale(): string {
  try {
    return Intl.DateTimeFormat().resolvedOptions().locale;
  } catch {
    return 'en';
  }
}

export function uiCopy(locale: string = deviceLocale()): typeof es {
  return locale.toLowerCase().split(/[-_]/)[0] === 'es' ? es : en;
}

export function tabLabel(route: string, locale?: string): string {
  const key = Object.prototype.hasOwnProperty.call(tabKeys, route) ? tabKeys[route] : undefined;
  return key ? uiCopy(locale)[key] : route;
}
