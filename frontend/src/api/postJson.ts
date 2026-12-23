export type PostOutcome<T> =
  | { readonly kind: 'answer'; readonly response: T }
  | { readonly kind: 'invalid' }
  | { readonly kind: 'failed' }

/**
 * Posts a JSON body to an API URL and maps the answer: 2xx is an answer with the parsed body, 400
 * is invalid input, anything else and network errors are failures. The body travels only in the
 * request body; nothing is logged or stored (NFR-001/002). Rejects with an AbortError when the
 * signal aborts the request.
 */
export async function postJson<T>(url: string, body: unknown, signal: AbortSignal): Promise<PostOutcome<T>> {
  try {
    const response = await fetch(url, {
      method: 'POST',
      headers: { 'Content-Type': 'application/json', Accept: 'application/json' },
      body: JSON.stringify(body),
      signal,
    })
    return await toOutcome<T>(response)
  } catch (error) {
    if (isAbortError(error)) {
      throw error
    }
    return { kind: 'failed' }
  }
}

async function toOutcome<T>(response: Response): Promise<PostOutcome<T>> {
  if (response.ok) {
    return { kind: 'answer', response: (await response.json()) as T }
  }
  return response.status === 400 ? { kind: 'invalid' } : { kind: 'failed' }
}

function isAbortError(error: unknown): boolean {
  return error instanceof DOMException && error.name === 'AbortError'
}
