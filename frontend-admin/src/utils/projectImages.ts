/**
 * Project imageUrl parsing (audit §27e) — mirror of
 * frontend-public/shared/utils/projectImages.ts (keep both in sync).
 *
 * A project's `imageUrl` may carry MULTIPLE image URLs separated by commas
 * (semicolons/newlines also accepted). Consumers must parse, never use the
 * raw string as one URL (blank hero otherwise).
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
