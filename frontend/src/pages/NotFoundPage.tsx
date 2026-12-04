import { Link } from 'react-router'
import { MapPinOff } from 'lucide-react'
import { Button } from '@/components/ui/button'

export function NotFoundPage() {
  return (
    <div className="mx-auto flex max-w-md flex-col items-center px-4 py-24 text-center">
      <div className="mb-5 flex size-14 items-center justify-center rounded-full bg-secondary text-muted-foreground">
        <MapPinOff className="size-6" />
      </div>
      <h1 className="text-2xl font-semibold">This page wandered off</h1>
      <p className="mt-2 text-muted-foreground">
        The link may be broken, or the item may no longer be listed. Ironic, we know.
      </p>
      <div className="mt-6 flex gap-2">
        <Button asChild><Link to="/browse">Browse items</Link></Button>
        <Button variant="outline" asChild><Link to="/">Home</Link></Button>
      </div>
    </div>
  )
}
