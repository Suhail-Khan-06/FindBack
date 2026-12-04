import '@testing-library/jest-dom/vitest'
import { cleanup } from '@testing-library/react'
import { afterEach, vi } from 'vitest'

// jsdom does not implement layout APIs used for chat auto-scroll.
Element.prototype.scrollIntoView = vi.fn()

afterEach(() => cleanup())
