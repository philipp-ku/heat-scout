// The diagonal stripes of areas without information, as image for the map and as CSS for the legend.
const RGB = [85, 85, 85] as const
const OPACITY = 0.6
const IMAGE_SIZE = 16
const STRIPE_WIDTH = 3

/** Image pixels per CSS pixel, for sharp stripes on high-resolution screens. */
export const HATCH_PIXEL_RATIO = 2

/** One tile of the pattern as raw RGBA pixels. */
export function hatchImage(): { width: number; height: number; data: Uint8ClampedArray } {
  const pixels = Array.from({ length: IMAGE_SIZE ** 2 }, (_, index) => {
    const x = index % IMAGE_SIZE
    const y = Math.floor(index / IMAGE_SIZE)
    const isStripe = (x + y) % IMAGE_SIZE < STRIPE_WIDTH
    return [...RGB, isStripe ? OPACITY * 255 : 0]
  })
  return { width: IMAGE_SIZE, height: IMAGE_SIZE, data: Uint8ClampedArray.from(pixels.flat()) }
}

/** The same pattern as CSS background image. */
export function hatchGradient(): string {
  const color = `rgb(${RGB.join(' ')} / ${OPACITY})`
  const stripeEnd = `${diagonalCssPixels(STRIPE_WIDTH)}px`
  const period = `${diagonalCssPixels(IMAGE_SIZE)}px`
  return `repeating-linear-gradient(135deg, ${color} 0 ${stripeEnd}, transparent ${stripeEnd} ${period})`
}

/** The distance across the stripes for a horizontal distance in the image. */
function diagonalCssPixels(imagePixels: number): string {
  return (imagePixels / HATCH_PIXEL_RATIO / Math.SQRT2).toFixed(2)
}
