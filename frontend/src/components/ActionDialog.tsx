import { useState, type ReactNode } from 'react'
import { Loader2 } from 'lucide-react'
import { Button, type ButtonProps } from '@/components/ui/button'
import {
  Dialog, DialogContent, DialogDescription, DialogFooter, DialogHeader, DialogTitle, DialogTrigger,
} from '@/components/ui/dialog'
import { Label } from '@/components/ui/label'
import { Textarea } from '@/components/ui/input'
import { errorMessage } from '@/lib/api'

interface ActionDialogProps {
  trigger: ReactNode
  title: string
  description: ReactNode
  confirmLabel: string
  confirmVariant?: ButtonProps['variant']
  /** Ask for a note. 'required' blocks confirmation until text is entered. */
  note?: { label: string; placeholder?: string; required?: boolean; maxLength?: number }
  children?: ReactNode
  onConfirm: (note: string) => Promise<unknown>
}

/** Confirmation for consequential actions, with optional reason/note and inline error display. */
export function ActionDialog({
  trigger, title, description, confirmLabel, confirmVariant = 'default', note, children, onConfirm,
}: ActionDialogProps) {
  const [open, setOpen] = useState(false)
  const [text, setText] = useState('')
  const [pending, setPending] = useState(false)
  const [error, setError] = useState<string | null>(null)
  const blocked = !!note?.required && text.trim().length === 0

  return (
    <Dialog
      open={open}
      onOpenChange={(o) => {
        setOpen(o)
        if (!o) {
          setText('')
          setError(null)
        }
      }}
    >
      <DialogTrigger asChild>{trigger}</DialogTrigger>
      <DialogContent>
        <DialogHeader>
          <DialogTitle>{title}</DialogTitle>
          <DialogDescription>{description}</DialogDescription>
        </DialogHeader>
        {children}
        {note && (
          <div className="space-y-1.5">
            <Label htmlFor="action-note">
              {note.label}
              {!note.required && <span className="ml-1 font-normal text-muted-foreground">(optional)</span>}
            </Label>
            <Textarea
              id="action-note"
              value={text}
              maxLength={note.maxLength ?? 300}
              placeholder={note.placeholder}
              onChange={(e) => setText(e.target.value)}
              className="min-h-20"
            />
          </div>
        )}
        {error && <p role="alert" className="text-sm text-destructive">{error}</p>}
        <DialogFooter>
          <Button variant="outline" onClick={() => setOpen(false)} disabled={pending}>Cancel</Button>
          <Button
            variant={confirmVariant}
            disabled={pending || blocked}
            onClick={async () => {
              setPending(true)
              setError(null)
              try {
                await onConfirm(text.trim())
                setOpen(false)
                setText('')
              } catch (e) {
                setError(errorMessage(e))
              } finally {
                setPending(false)
              }
            }}
          >
            {pending && <Loader2 className="animate-spin" />}
            {confirmLabel}
          </Button>
        </DialogFooter>
      </DialogContent>
    </Dialog>
  )
}
