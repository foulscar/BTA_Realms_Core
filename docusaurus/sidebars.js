/** @type {import('@docusaurus/plugin-content-docs').SidebarsConfig} */
const sidebars = {
  serverSidebar: [
    'intro',
    {
      type: 'category',
      label: 'Getting started',
      collapsed: false,
      items: ['server/installation', 'server/quick-start', 'server/concepts'],
    },
    {
      type: 'category',
      label: 'Running realms',
      collapsed: false,
      items: ['server/commands', 'server/flags', 'server/templates', 'server/routing', 'server/personal-realms', 'server/player-saves'],
    },
    {
      type: 'category',
      label: 'Reference',
      items: ['server/settings', 'server/disk-layout', 'server/limitations'],
    },
  ],
  apiSidebar: [
    'api/overview',
    'api/handles',
    'api/routing',
    'api/examples',
  ],
};

export default sidebars;
