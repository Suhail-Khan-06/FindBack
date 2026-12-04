import { cn } from '@/lib/utils'

/** FindBack mark: a map pin whose centre is a "return" arrow — something found, on its way back. */
export function LogoMark({ className }: { className?: string }) {
  return (
    <svg viewBox="0 0 32 32" aria-hidden="true" className={cn('size-8', className)}>
      <rect width="32" height="32" rx="9" fill="var(--primary)" />
      <path
        d="M16 6.5a7.5 7.5 0 0 0-7.5 7.5c0 5.4 6.2 10.9 7 11.6a.8.8 0 0 0 1 0c.8-.7 7-6.2 7-11.6A7.5 7.5 0 0 0 16 6.5Z"
        fill="#fff"
      />
      <path d="M13.2 14.4a2.9 2.9 0 1 0 .9-2.2" fill="none" stroke="var(--primary)" strokeWidth="1.7" strokeLinecap="round" />
      <path d="m12.9 10.6 1.4 1.7-2 .6" fill="none" stroke="var(--primary)" strokeWidth="1.7" strokeLinecap="round" strokeLinejoin="round" />
    </svg>
  )
}

export function Logo({ className }: { className?: string }) {
  return (
    <span className={cn('inline-flex items-center gap-2', className)}>
      <LogoMark className="size-7" />
      <span className="font-display text-[19px] font-semibold tracking-tight">
        Find<span className="text-primary">Back</span>
      </span>
    </span>
  )
}
