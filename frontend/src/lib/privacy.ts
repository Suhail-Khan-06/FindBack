// Client-side mirror of the server's SensitiveDataGuard, used for an early, friendly warning.
// The server remains the authority and rejects these patterns regardless of what the client does.
const EMAIL = /[\w.+-]+@[\w-]+(\.[\w-]+)+/
const LONG_NUMBER = /(?<![\w])\+?\d(?:[\s.-]?\d){6,}(?![\w])/

export function containsSensitiveData(text: string | null | undefined): boolean {
  return !!text && (EMAIL.test(text) || LONG_NUMBER.test(text))
}

export const SENSITIVE_MESSAGE =
  'Looks like a phone number, email or ID number. Keep those out of public fields — use private notes or the claim chat.'
