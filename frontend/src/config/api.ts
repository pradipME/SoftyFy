/**
 * API Configuration for SoftyFy
 * Centralizes all API endpoints and base URLs
 * Uses VITE_API_BASE env variable for the backend URL (set by Render/nginx proxy)
 * Falls back to relative URLs for local development
 */

// Development: Flask backend runs on port 5000
// Production: Can be overridden via VITE_API_BASE environment variable
const defaultBase =
  typeof window !== 'undefined' &&
  window.location.hostname !== 'localhost' &&
  window.location.hostname !== '127.0.0.1'
    ? `http://${window.location.hostname}:5000`
    : 'http://localhost:5000';

export const API_BASE = import.meta.env.VITE_API_BASE || defaultBase;

export const API_ENDPOINTS = {
  health: '/health',
  search: '/search',
  getStream: '/get-stream',
  songDetails: '/song-details',
  // Phase 2 extended endpoints
  artist: '/artist',
  album: '/album',
  playlist: '/playlist',
  charts: '/charts',
  categories: '/categories',
  newReleases: '/new-releases',
  radio: '/radio',
  searchAll: '/search-all',
} as const;

export function buildUrl(endpoint: string, params?: Record<string, string | number>): string {
  const url = new URL(`${API_BASE}${endpoint}`);
  if (params) {
    Object.entries(params).forEach(([key, value]) => {
      url.searchParams.append(key, String(value));
    });
  }
  return url.toString();
}