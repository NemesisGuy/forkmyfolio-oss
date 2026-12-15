/**
 * Project imageUrl parsing (audit §27e).
 *
 * A project's `imageUrl` may carry MULTIPLE image URLs separated by commas
 * (semicolons/newlines also accepted — owners paste lists from docs).
 * Historically every consumer used the raw string as ONE url, so a
 * multi-image value rendered a blank hero/thumbnail. These helpers are the
 * single parsing rule for both frontends.
 */
export function parseProjectImages(imageUrl?: string | null): string[] {
  if (!imageUrl) return [];
  return imageUrl
    .split(/[,;\n]+/)
    .map((part) => part.trim())
    .filter(Boolean);
}

/** First image of the list (list thumbnails, OG/Twitter cards). */
export function firstProjectImage(imageUrl?: string | null): string | undefined {
  return parseProjectImages(imageUrl)[0];
}
