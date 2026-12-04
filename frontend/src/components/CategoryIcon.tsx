import { Backpack, BookOpen, CreditCard, Glasses, Headphones, KeyRound, Package, Shirt, Wallet, type LucideIcon } from 'lucide-react'
import type { Category, ReportType } from '@/lib/types'
import { cn } from '@/lib/utils'

const CATEGORY_ICONS: Record<Category, LucideIcon> = {
  WALLETS: Wallet,
  ID_CARDS: CreditCard,
  KEYS: KeyRound,
  ELECTRONICS: Headphones,
  BAGS: Backpack,
  CLOTHING: Shirt,
  BOOKS: BookOpen,
  ACCESSORIES: Glasses,
  OTHER: Package,
}

export function CategoryIcon({ category, className }: { category: Category; className?: string }) {
  const Icon = CATEGORY_ICONS[category]
  return <Icon className={className} aria-hidden="true" />
}

/** Shown when a report has no photo: a soft tile tinted by report type with the category glyph. */
export function ItemPlaceholder({ category, type, className, iconClassName }: {
  category: Category
  type: ReportType
  className?: string
  iconClassName?: string
}) {
  return (
    <div
      className={cn(
        'flex items-center justify-center',
        type === 'LOST' ? 'bg-lost-soft text-lost/70' : 'bg-found-soft text-found/70',
        className,
      )}
    >
      <CategoryIcon category={category} className={cn('size-10 stroke-[1.4]', iconClassName)} />
    </div>
  )
}

export function ItemImage({ photoUrl, category, type, title, className, iconClassName }: {
  photoUrl: string | null
  category: Category
  type: ReportType
  title: string
  className?: string
  iconClassName?: string
}) {
  if (!photoUrl) return <ItemPlaceholder category={category} type={type} className={className} iconClassName={iconClassName} />
  return <img src={photoUrl} alt={title} loading="lazy" decoding="async" className={cn('object-cover', className)} />
}
