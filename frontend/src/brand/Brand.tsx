import './Brand.css'

/** The logo: the symbol with the name of the product (US-702). */
export function Brand() {
  return (
    <div className="brand">
      <svg className="brand__symbol" viewBox="0 0 64 64" aria-hidden="true">
        <path className="brand__m" d="M6 57V23L19 8 32 22 45 8 58 23V57" />
        <path className="brand__h" d="M23 35V57M41 35V57M23 46H41" />
      </svg>
      <span>MyHeatPlan</span>
    </div>
  )
}
