// @ts-check
import {themes as prismThemes} from 'prism-react-renderer';

/** @type {import('@docusaurus/types').Config} */
const config = {
  title: 'Realms! Core',
  tagline: 'Runtime realms, templates and dimensions for Better than Adventure servers',
  favicon: 'img/favicon.ico',
  future: {v4: true},
  url: 'https://foulscar.github.io',
  baseUrl: '/BTA_Realms_Core/',
  organizationName: 'foulscar',
  projectName: 'BTA_Realms_Core',
  trailingSlash: false,
  onBrokenLinks: 'throw',
  i18n: {defaultLocale: 'en', locales: ['en']},
  presets: [
    [
      'classic',
      /** @type {import('@docusaurus/preset-classic').Options} */
      ({
        docs: {sidebarPath: './sidebars.js', routeBasePath: '/'},
        blog: false,
        theme: {customCss: './src/css/custom.css'},
      }),
    ],
  ],
  themeConfig:
    /** @type {import('@docusaurus/preset-classic').ThemeConfig} */
    ({
      navbar: {
        title: 'Realms! Core',
        logo: {alt: 'Realms! Core', src: 'img/logo.svg'},
        items: [
          {type: 'docSidebar', sidebarId: 'serverSidebar', position: 'left', label: 'Server Docs'},
          {type: 'docSidebar', sidebarId: 'apiSidebar', position: 'left', label: 'API Docs'},
        ],
      },
      footer: {style: 'dark', copyright: 'Realms! Core. A server-side Fabric mod for Better than Adventure 8.0.1.'},
      prism: {
        theme: prismThemes.github,
        darkTheme: prismThemes.dracula,
        additionalLanguages: ['java', 'properties', 'json'],
      },
    }),
};

export default config;
