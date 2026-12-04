import { useEffect, useMemo, useRef, useState } from 'react'
import { Link, useNavigate, useParams } from 'react-router'
import { useQuery, useQueryClient } from '@tanstack/react-query'
import { Controller, useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { z } from 'zod'
import { toast } from 'sonner'
import { ArrowLeft, Camera, ImagePlus, Loader2, Lock, ShieldCheck, Trash2 } from 'lucide-react'
import { CategoryIcon } from '@/components/CategoryIcon'
import { Field } from '@/components/FormField'
import { ErrorState } from '@/components/States'
import { Button } from '@/components/ui/button'
import { Card, CardContent } from '@/components/ui/card'
import { Input, NativeSelect, Textarea } from '@/components/ui/input'
import { Skeleton } from '@/components/ui/skeleton'
import { api, ApiError, errorMessage } from '@/lib/api'
import { CATEGORIES, CATEGORY_LABELS, COLORS, COLOR_LABELS, COLOR_SWATCHES, campusDateTimeParts, campusToday } from '@/lib/format'
import { ImageError, prepareImage, validateImageFile } from '@/lib/image'
import { containsSensitiveData, SENSITIVE_MESSAGE } from '@/lib/privacy'
import type { Category, ItemColor, ReportDetail, ReportFormPayload, ReportType } from '@/lib/types'
import { cn } from '@/lib/utils'

const noSensitive = (s: string | undefined) => !containsSensitiveData(s)

function buildSchema(type: ReportType) {
  return z
    .object({
      title: z.string().trim().min(3, 'Give the item a short title (at least 3 characters)').max(100, 'Keep the title under 100 characters')
        .refine(noSensitive, SENSITIVE_MESSAGE),
      category: z.enum(CATEGORIES as [Category, ...Category[]], { message: 'Choose a category' }),
      brand: z.string().trim().max(60, 'Brand must be at most 60 characters').refine(noSensitive, SENSITIVE_MESSAGE),
      color: z.string(),
      description: z.string().trim().min(10, 'Describe the item in at least 10 characters').max(2000)
        .refine(noSensitive, SENSITIVE_MESSAGE),
      locationCode: z.string().min(1, 'Choose where it was ' + (type === 'LOST' ? 'lost' : 'found')),
      locationDetail: z.string().trim().max(120, 'Keep this under 120 characters').refine(noSensitive, SENSITIVE_MESSAGE),
      occurredDate: z.string().min(1, 'Choose a date').refine((d) => d <= campusToday(), 'The date cannot be in the future'),
      occurredTime: z.string(),
      verificationQuestion: z.string().trim().max(200, 'Keep the question under 200 characters'),
      privateNotes: z.string().trim().max(1000, 'Keep private notes under 1000 characters'),
    })
    .superRefine((v, ctx) => {
      if (type === 'FOUND' && v.verificationQuestion.length < 10) {
        ctx.addIssue({
          code: 'custom',
          path: ['verificationQuestion'],
          message: 'Ask a question only the real owner can answer (at least 10 characters)',
        })
      }
    })
}

type FormValues = z.infer<ReturnType<typeof buildSchema>>

const EMPTY: FormValues = {
  title: '', category: undefined as unknown as Category, brand: '', color: '', description: '', locationCode: '',
  locationDetail: '', occurredDate: campusToday(), occurredTime: '', verificationQuestion: '', privateNotes: '',
}

function toValues(r: ReportDetail): FormValues {
  const { date, time } = campusDateTimeParts(r.occurredAt)
  return {
    title: r.title, category: r.category, brand: r.brand ?? '', color: r.color ?? '', description: r.description,
    locationCode: r.location.code, locationDetail: r.locationDetail ?? '', occurredDate: date,
    occurredTime: r.timeKnown ? time : '', verificationQuestion: r.verificationQuestion ?? '',
    privateNotes: r.privateNotes ?? '',
  }
}

function toPayload(v: FormValues): ReportFormPayload {
  const blank = (s: string) => (s.trim() ? s.trim() : null)
  return {
    title: v.title.trim(), category: v.category, brand: blank(v.brand), color: (v.color || null) as ItemColor | null,
    description: v.description.trim(), locationCode: v.locationCode, locationDetail: blank(v.locationDetail),
    occurredDate: v.occurredDate, occurredTime: v.occurredTime || null,
    verificationQuestion: blank(v.verificationQuestion), privateNotes: blank(v.privateNotes),
  }
}

const SERVER_FIELDS: (keyof FormValues)[] = [
  'title', 'category', 'brand', 'color', 'description', 'locationCode', 'locationDetail', 'occurredDate',
  'occurredTime', 'verificationQuestion', 'privateNotes',
]

function Section({ step, title, description, children }: { step: number; title: string; description?: string; children: React.ReactNode }) {
  return (
    <Card>
      <CardContent className="grid gap-6 pt-6 md:grid-cols-[220px_1fr]">
        <div>
          <p className="font-display text-sm font-semibold text-muted-foreground">0{step}</p>
          <h2 className="mt-1 font-sans text-base font-semibold">{title}</h2>
          {description && <p className="mt-1 text-sm text-muted-foreground">{description}</p>}
        </div>
        <div className="flex flex-col gap-5">{children}</div>
      </CardContent>
    </Card>
  )
}

function PhotoPicker({ existingUrl, file, onFile, onRemoveExisting, removedExisting }: {
  existingUrl: string | null
  file: File | null
  onFile: (f: File | null) => void
  onRemoveExisting: () => void
  removedExisting: boolean
}) {
  const inputRef = useRef<HTMLInputElement>(null)
  const [error, setError] = useState<string | null>(null)
  const preview = useMemo(() => (file ? URL.createObjectURL(file) : null), [file])
  useEffect(() => () => {
    if (preview) URL.revokeObjectURL(preview)
  }, [preview])
  const shown = preview ?? (removedExisting ? null : existingUrl)

  return (
    <div>
      {shown ? (
        <div className="relative w-full max-w-sm overflow-hidden rounded-xl border">
          <img src={shown} alt="Selected item" className="aspect-[4/3] w-full object-cover" />
          <div className="absolute right-2 bottom-2 flex gap-2">
            <Button type="button" size="sm" variant="outline" onClick={() => inputRef.current?.click()}><Camera />Replace</Button>
            <Button
              type="button"
              size="icon-sm"
              variant="outline"
              aria-label="Remove photo"
              onClick={() => (file ? onFile(null) : onRemoveExisting())}
            >
              <Trash2 />
            </Button>
          </div>
        </div>
      ) : (
        <button
          type="button"
          onClick={() => inputRef.current?.click()}
          className="flex w-full max-w-sm flex-col items-center gap-2 rounded-xl border-2 border-dashed bg-secondary/40 px-6 py-8 text-center hover:bg-secondary"
        >
          <ImagePlus className="size-6 text-muted-foreground" />
          <span className="text-sm font-medium">Add a photo</span>
          <span className="text-xs text-muted-foreground">JPEG, PNG or WebP · location data is removed</span>
        </button>
      )}
      <input
        ref={inputRef}
        type="file"
        accept="image/jpeg,image/png,image/webp"
        className="sr-only"
        aria-label="Photo"
        onChange={(e) => {
          const f = e.target.files?.[0]
          e.target.value = ''
          if (!f) return
          try {
            validateImageFile(f)
            setError(null)
            onFile(f)
          } catch (err) {
            setError(err instanceof ImageError ? err.message : 'That file cannot be used.')
          }
        }}
      />
      {error && <p role="alert" className="mt-2 text-[13px] font-medium text-destructive">{error}</p>}
    </div>
  )
}

export default function ReportFormPage({ type: typeProp }: { type?: ReportType }) {
  const { id } = useParams()
  const editId = id ? Number(id) : null
  const existing = useQuery({
    queryKey: ['report', editId],
    queryFn: () => api.reports.get(editId!),
    enabled: editId !== null,
  })
  if (editId !== null) {
    if (existing.isPending) {
      return <div className="mx-auto max-w-4xl space-y-4 px-4 py-10"><Skeleton className="h-10 w-64" /><Skeleton className="h-72 w-full" /></div>
    }
    if (existing.isError) return <div className="mx-auto max-w-lg px-4 py-16"><ErrorState error={existing.error} /></div>
    if (!existing.data.viewerIsOwner || existing.data.status !== 'ACTIVE') {
      return <div className="mx-auto max-w-lg px-4 py-16"><ErrorState error={new Error('Only the owner can edit an active report.')} /></div>
    }
    return <ReportForm type={existing.data.type} existing={existing.data} />
  }
  return <ReportForm key={typeProp} type={typeProp ?? 'LOST'} existing={null} />
}

function ReportForm({ type, existing }: { type: ReportType; existing: ReportDetail | null }) {
  const navigate = useNavigate()
  const queryClient = useQueryClient()
  const locations = useQuery({ queryKey: ['locations'], queryFn: api.meta.locations, staleTime: Infinity })
  const [photo, setPhoto] = useState<File | null>(null)
  const [removePhoto, setRemovePhoto] = useState(false)
  const [formError, setFormError] = useState<string | null>(null)
  const form = useForm<FormValues>({
    resolver: zodResolver(buildSchema(type)),
    defaultValues: existing ? toValues(existing) : EMPTY,
  })
  const { register, control, formState: { errors, isSubmitting } } = form
  const isLost = type === 'LOST'
  const verb = isLost ? 'lost' : 'found'

  const onSubmit = form.handleSubmit(async (values) => {
    setFormError(null)
    let saved: ReportDetail
    try {
      saved = existing ? await api.reports.update(existing.id, toPayload(values)) : await api.reports.create(type, toPayload(values))
    } catch (e) {
      if (e instanceof ApiError && e.fieldErrors.length) {
        e.fieldErrors.forEach((fe) => {
          if ((SERVER_FIELDS as string[]).includes(fe.field)) form.setError(fe.field as keyof FormValues, { message: fe.message })
        })
      }
      setFormError(errorMessage(e))
      window.scrollTo({ top: 0, behavior: 'smooth' })
      return
    }
    try {
      if (photo) await api.reports.uploadPhoto(saved.id, await prepareImage(photo))
      else if (removePhoto && existing?.photoUrl) await api.reports.deletePhoto(saved.id)
    } catch (e) {
      toast.error(`Your report was saved, but the photo failed: ${errorMessage(e)}`)
    }
    queryClient.invalidateQueries({ queryKey: ['reports'] })
    queryClient.invalidateQueries({ queryKey: ['report', saved.id] })
    queryClient.invalidateQueries({ queryKey: ['dashboard'] })
    if (existing) {
      toast.success('Changes saved')
      navigate(`/items/${saved.id}`)
    } else {
      toast.success(isLost ? 'Lost report published' : 'Found report published — thank you!')
      navigate(`/items/${saved.id}/matches?new=1`)
    }
  })

  return (
    <div className="mx-auto max-w-4xl px-4 py-8 sm:px-6 sm:py-10">
      <Button variant="ghost" size="sm" asChild className="-ml-2 mb-4 text-muted-foreground">
        <Link to={existing ? `/items/${existing.id}` : '/report'}><ArrowLeft />Back</Link>
      </Button>
      <div className="mb-8">
        <p className={cn('mb-2 text-sm font-semibold', isLost ? 'text-lost-ink' : 'text-found-ink')}>
          {existing ? 'Edit report' : isLost ? 'Report a lost item' : 'Report a found item'}
        </p>
        <h1 className="text-2xl font-semibold sm:text-3xl">
          {existing ? existing.title : isLost ? 'What did you lose?' : 'What did you find?'}
        </h1>
        <p className="mt-1.5 max-w-2xl text-muted-foreground">
          {isLost
            ? 'The more specific you are, the better FindBack can match it with items people hand in.'
            : 'Describe it well enough to be recognised — but keep one identifying detail back for the verification question.'}
        </p>
      </div>

      {formError && (
        <div role="alert" className="mb-6 rounded-xl border border-destructive/30 bg-[oklch(0.97_0.02_27)] px-4 py-3 text-sm text-destructive">
          {formError}
        </div>
      )}

      <form onSubmit={onSubmit} noValidate className="flex flex-col gap-5">
        <Section step={1} title="The item" description="What it is and what it looks like.">
          <Controller
            control={control}
            name="category"
            render={({ field }) => (
              <fieldset>
                <legend className="mb-2 text-sm font-medium">Category</legend>
                <div role="radiogroup" aria-label="Category" className="grid grid-cols-3 gap-2 sm:grid-cols-5">
                  {CATEGORIES.map((c) => (
                    <button
                      key={c}
                      type="button"
                      role="radio"
                      aria-checked={field.value === c}
                      onClick={() => field.onChange(c)}
                      className={cn(
                        'flex flex-col items-center gap-1.5 rounded-xl border px-2 py-3 text-center text-xs transition-colors',
                        field.value === c ? 'border-primary bg-accent text-accent-foreground ring-1 ring-primary' : 'bg-card hover:bg-secondary',
                      )}
                    >
                      <CategoryIcon category={c} className="size-5" />
                      {CATEGORY_LABELS[c]}
                    </button>
                  ))}
                </div>
                {errors.category && <p className="mt-1.5 text-[13px] font-medium text-destructive">{errors.category.message}</p>}
              </fieldset>
            )}
          />
          <Field label="Title" hint="A short name, e.g. “Black leather wallet”." error={errors.title?.message}>
            <Input maxLength={100} {...register('title')} />
          </Field>
          <div className="grid gap-5 sm:grid-cols-2">
            <Field label="Brand" optional error={errors.brand?.message}>
              <Input maxLength={60} {...register('brand')} />
            </Field>
            <Controller
              control={control}
              name="color"
              render={({ field }) => (
                <fieldset>
                  <legend className="mb-2 text-sm font-medium">Main colour <span className="font-normal text-muted-foreground">(optional)</span></legend>
                  <div className="flex flex-wrap gap-1.5" role="radiogroup" aria-label="Main colour">
                    {COLORS.map((c) => (
                      <button
                        key={c}
                        type="button"
                        role="radio"
                        aria-checked={field.value === c}
                        aria-label={COLOR_LABELS[c]}
                        title={COLOR_LABELS[c]}
                        onClick={() => field.onChange(field.value === c ? '' : c)}
                        className={cn(
                          'size-7 rounded-full border shadow-xs transition',
                          field.value === c ? 'ring-2 ring-primary ring-offset-2' : 'hover:scale-110',
                        )}
                        style={{ background: COLOR_SWATCHES[c] }}
                      />
                    ))}
                  </div>
                  <p className="mt-1.5 text-[13px] text-muted-foreground">{field.value ? COLOR_LABELS[field.value as ItemColor] : 'Not specified'}</p>
                </fieldset>
              )}
            />
          </div>
          <Field
            label="Description"
            hint="Distinctive features: stickers, scratches, what was inside. No phone numbers or ID numbers."
            error={errors.description?.message}
          >
            <Textarea rows={4} maxLength={2000} {...register('description')} />
          </Field>
        </Section>

        <Section step={2} title={`Where and when`} description={`Your best guess helps — FindBack allows for uncertainty.`}>
          <div className="grid gap-5 sm:grid-cols-2">
            <Field label={isLost ? 'Where did you last have it?' : 'Where did you find it?'} error={errors.locationCode?.message}>
              <NativeSelect {...register('locationCode')}>
                <option value="">Choose a place</option>
                {locations.data?.map((l) => (
                  <option key={l.code} value={l.code}>{l.name}</option>
                ))}
              </NativeSelect>
            </Field>
            <Field label="More detail" optional hint="e.g. “2nd floor reading room”" error={errors.locationDetail?.message}>
              <Input maxLength={120} {...register('locationDetail')} />
            </Field>
          </div>
          <div className="grid gap-5 sm:grid-cols-2">
            <Field label={`Date ${verb}`} error={errors.occurredDate?.message}>
              <Input type="date" max={campusToday()} {...register('occurredDate')} />
            </Field>
            <Field label="Approximate time" optional hint="Leave empty if you're not sure." error={errors.occurredTime?.message}>
              <Input type="time" {...register('occurredTime')} />
            </Field>
          </div>
        </Section>

        <Section step={3} title="Photo" description={isLost ? 'An older photo of the item works too.' : 'Avoid showing identifying details like names or card numbers.'}>
          <PhotoPicker
            existingUrl={existing?.photoUrl ?? null}
            file={photo}
            onFile={(f) => {
              setPhoto(f)
              if (f) setRemovePhoto(false)
            }}
            removedExisting={removePhoto}
            onRemoveExisting={() => setRemovePhoto(true)}
          />
        </Section>

        <Section
          step={4}
          title={isLost ? 'Private details' : 'Ownership check'}
          description={isLost ? 'Only you will see this.' : 'Only you will see the expected answer.'}
        >
          {!isLost && (
            <div className="flex gap-3 rounded-xl bg-accent/60 p-4 text-sm text-accent-foreground">
              <ShieldCheck className="mt-0.5 size-5 shrink-0" />
              <p>
                Anyone claiming this item must answer your question. Pick something not visible in the listing — what's
                inside, an engraving, a sticker on the back.
              </p>
            </div>
          )}
          {!isLost && (
            <Field label="Verification question" error={errors.verificationQuestion?.message}>
              <Input maxLength={200} placeholder="e.g. What is written on the card in the front slot?" {...register('verificationQuestion')} />
            </Field>
          )}
          <Field
            label={<span className="inline-flex items-center gap-1.5"><Lock className="size-3.5" />{isLost ? 'Private notes' : 'Expected answer & notes'}</span>}
            optional={isLost}
            hint={isLost ? 'Serial numbers or identifying marks you can use to prove ownership later.' : 'Never shown to claimants. Helps you judge their answer.'}
            error={errors.privateNotes?.message}
          >
            <Textarea rows={3} maxLength={1000} {...register('privateNotes')} />
          </Field>
        </Section>

        <div className="sticky bottom-16 z-10 -mx-4 flex justify-end gap-2 border-t bg-background/90 px-4 py-3 backdrop-blur sm:static sm:mx-0 sm:border-0 sm:bg-transparent sm:p-0 md:bottom-0">
          <Button type="button" variant="outline" onClick={() => navigate(-1)}>Cancel</Button>
          <Button type="submit" size="lg" disabled={isSubmitting}>
            {isSubmitting && <Loader2 className="animate-spin" />}
            {existing ? 'Save changes' : isLost ? 'Publish lost report' : 'Publish found report'}
          </Button>
        </div>
      </form>
    </div>
  )
}
