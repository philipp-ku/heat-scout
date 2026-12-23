// Test double for window.matchMedia, which jsdom does not have. setup.ts installs it before every
// test with the wide layout; a test chooses the stacked layout of small screens explicitly.
const STACKED_LAYOUT_QUERY = '(max-width: 50rem)'

export function stubMatchMedia({ stackedLayout }: { readonly stackedLayout: boolean }): void {
  window.matchMedia = (query: string) =>
    Object.assign(new EventTarget(), {
      matches: stackedLayout && query === STACKED_LAYOUT_QUERY,
      media: query,
      onchange: null,
      addListener: () => {},
      removeListener: () => {},
    }) as MediaQueryList
}
