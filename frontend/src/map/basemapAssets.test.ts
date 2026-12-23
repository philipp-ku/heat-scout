import { describe, expect, it } from 'vitest'

// The self-hosted files of the base map in public/basemap (ADR-0006). Reading them through
// import.meta.glob makes a missing file a failed expectation instead of a failed import.
const texts = import.meta.glob<string>('/public/basemap/{fonts,sprites}/*.{txt,md,json}', {
  query: '?raw',
  import: 'default',
  eager: true,
})
const images = Object.keys(import.meta.glob('/public/basemap/sprites/*.png'))

describe('base map assets', () => {
  it('given the fonts, when they are published, then the SIL Open Font License is kept next to them', () => {
    expect(texts['/public/basemap/fonts/OFL.txt'] ?? '').toContain('SIL Open Font License, Version 1.1')
    expect(texts['/public/basemap/fonts/OFL.txt'] ?? '').toContain('The Noto Project Authors')
  })

  it('given the sprites, when they are published, then the MIT license of Mapzen is kept next to them', () => {
    expect(texts['/public/basemap/sprites/LICENSE.md'] ?? '').toContain('MIT License')
    expect(texts['/public/basemap/sprites/LICENSE.md'] ?? '').toContain('Copyright (c) 2017 Mapzen')
  })

  it.each([
    { file: 'white', pixelRatio: 1 },
    { file: 'white@2x', pixelRatio: 2 },
  ])('given pixel ratio $pixelRatio, when the sprite $file is read, then image and index exist', ({ file, pixelRatio }) => {
    expect(images).toContain(`/public/basemap/sprites/${file}.png`)

    const index = JSON.parse(texts[`/public/basemap/sprites/${file}.json`] ?? '{}') as Record<string, object>
    expect(index).toHaveProperty('townspot', expect.objectContaining({ pixelRatio }))
  })
})
