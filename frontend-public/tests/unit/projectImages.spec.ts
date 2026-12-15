import { describe, it, expect } from 'vitest';
import { parseProjectImages, firstProjectImage } from '../../shared/utils/projectImages';

/**
 * §27e: project imageUrl may carry multiple comma-separated image URLs.
 * Consumers must parse — the raw string rendered a blank hero/thumbnail.
 */
describe('parseProjectImages', () => {
  it('parses a single URL unchanged', () => {
    expect(parseProjectImages('https://example.com/hero.png')).toEqual(['https://example.com/hero.png']);
  });

  it('splits comma/semicolon/newline separated lists and trims', () => {
    expect(parseProjectImages('https://a.com/1.png, https://a.com/2.png')).toEqual([
      'https://a.com/1.png',
      'https://a.com/2.png',
    ]);
    expect(parseProjectImages('https://a.com/1.png;https://a.com/2.png\nhttps://a.com/3.png')).toEqual([
      'https://a.com/1.png',
      'https://a.com/2.png',
      'https://a.com/3.png',
    ]);
  });

  it('returns [] for empty/null/undefined and drops blank segments', () => {
    expect(parseProjectImages('')).toEqual([]);
    expect(parseProjectImages(null)).toEqual([]);
    expect(parseProjectImages(undefined)).toEqual([]);
    expect(parseProjectImages(' , ; ')).toEqual([]);
  });

  it('firstProjectImage returns the first entry', () => {
    expect(firstProjectImage('https://a.com/1.png,https://a.com/2.png')).toBe('https://a.com/1.png');
    expect(firstProjectImage('')).toBeUndefined();
  });
});
