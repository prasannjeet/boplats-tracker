import { createApp } from 'vue';

import App from './App.vue';
import router from './router';
import { loadLabels } from './lib/labels';
import './styles/tokens.css';
import './styles/global.css';

createApp(App).use(router).mount('#app');

void loadLabels();
