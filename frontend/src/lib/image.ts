/**
 * Prepares a photo in the browser before upload: applies the EXIF orientation, scales the longest side
 * to at most 1600 px and re-encodes as JPEG. Re-encoding drops EXIF (including GPS) before the bytes
 * leave the device; the server re-encodes again, so privacy never depends on this step alone.
 */
export const MAX_INPUT_BYTES = 15 * 1024 * 1024
export const MAX_DIMENSION = 1600
const ACCEPTED = ['image/jpeg', 'image/png', 'image/webp']

export class ImageError extends Error {}

export function validateImageFile(file: File): void {
  if (!ACCEPTED.includes(file.type)) throw new ImageError('Choose a JPEG, PNG or WebP photo.')
  if (file.size > MAX_INPUT_BYTES) throw new ImageError('That photo is larger than 15 MB. Choose a smaller one.')
}

export function scaledSize(width: number, height: number, max = MAX_DIMENSION): { width: number; height: number } {
  const longest = Math.max(width, height)
  if (longest <= max) return { width, height }
  const ratio = max / longest
  return { width: Math.round(width * ratio), height: Math.round(height * ratio) }
}

export async function prepareImage(file: File): Promise<Blob> {
  validateImageFile(file)
  let bitmap: ImageBitmap
  try {
    bitmap = await createImageBitmap(file, { imageOrientation: 'from-image' })
  } catch {
    throw new ImageError('We could not read that image. Try a different photo.')
  }
  const { width, height } = scaledSize(bitmap.width, bitmap.height)
  const canvas = document.createElement('canvas')
  canvas.width = width
  canvas.height = height
  const ctx = canvas.getContext('2d')
  if (!ctx) throw new ImageError('Your browser could not process the image.')
  ctx.fillStyle = '#ffffff' // flatten PNG transparency onto white for JPEG
  ctx.fillRect(0, 0, width, height)
  ctx.drawImage(bitmap, 0, 0, width, height)
  bitmap.close()
  const blob = await new Promise<Blob | null>((resolve) => canvas.toBlob(resolve, 'image/jpeg', 0.85))
  if (!blob) throw new ImageError('Your browser could not process the image.')
  return blob
}
