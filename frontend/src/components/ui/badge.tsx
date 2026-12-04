import * as React from 'react'
import { cva, type VariantProps } from 'class-variance-authority'
import { cn } from '@/lib/utils'

export const badgeVariants = cva(
  'inline-flex items-center gap-1 whitespace-nowrap rounded-full px-2.5 py-0.5 text-xs font-medium [&_svg]:size-3',
  {
    variants: {
      variant: {
        neutral: 'bg-secondary text-secondary-foreground',
        outline: 'border bg-card text-foreground',
        lost: 'bg-lost-soft text-lost-ink',
        found: 'bg-found-soft text-found-ink',
        returned: 'bg-returned-soft text-returned-ink',
        success: 'bg-[oklch(0.95_0.04_150)] text-[oklch(0.4_0.1_150)]',
        warning: 'bg-[oklch(0.96_0.05_85)] text-[oklch(0.45_0.1_70)]',
        danger: 'bg-[oklch(0.95_0.03_27)] text-[oklch(0.48_0.17_27)]',
      },
    },
    defaultVariants: { variant: 'neutral' },
  },
)

export function Badge({ className, variant, ...props }: React.ComponentProps<'span'> & VariantProps<typeof badgeVariants>) {
  return <span data-slot="badge" className={cn(badgeVariants({ variant }), className)} {...props} />
}
