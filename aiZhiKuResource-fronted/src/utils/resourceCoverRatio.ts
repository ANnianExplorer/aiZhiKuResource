export const documentCoverRatio = '4 / 5'

export function resourceCoverRatio(width?: number, height?: number, fallback = '4 / 3') {
  if (!width || !height || !Number.isFinite(width) || !Number.isFinite(height)) return fallback
  if (width <= 0 || height <= 0) return fallback

  // Keep extreme panoramas and very tall scans legible in the feed.
  return Math.min(2.4, Math.max(0.56, width / height))
}
