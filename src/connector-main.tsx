import React from 'react';
import { createRoot } from 'react-dom/client';
import Connector from './Connector';
import './style.css';

createRoot(document.getElementById('root')!).render(
  <React.StrictMode><Connector /></React.StrictMode>
);