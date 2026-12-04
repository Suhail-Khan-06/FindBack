import { useState } from 'react'
import { Link, Navigate, useNavigate, useSearchParams } from 'react-router'
import { useForm } from 'react-hook-form'
import { zodResolver } from '@hookform/resolvers/zod'
import { useQuery } from '@tanstack/react-query'
import { z } from 'zod'
import { Eye, EyeOff, Loader2 } from 'lucide-react'
import { Field } from '@/components/FormField'
import { LogoMark } from '@/components/Logo'
import { Button } from '@/components/ui/button'
import { Input } from '@/components/ui/input'
import { api, ApiError, errorMessage } from '@/lib/api'
import { useAuth } from '@/lib/auth-context'
import { safeNext } from '@/lib/navigation'

const loginSchema = z.object({
  email: z.string().trim().min(1, 'Enter your email').email('Enter a valid email address'),
  password: z.string().min(1, 'Enter your password'),
})

const registerSchema = z.object({
  displayName: z
    .string()
    .trim()
    .min(2, 'Name must be at least 2 characters')
    .max(60, 'Name must be at most 60 characters')
    .regex(/^\p{L}[\p{L} .'-]*$/u, "Use letters, spaces, . ' and - only"),
  email: z.string().trim().min(1, 'Enter your email').email('Enter a valid email address').max(254),
  password: z.string().min(8, 'Use at least 8 characters').max(72, 'Use at most 72 characters'),
})

function AuthShell({ title, subtitle, children, footer }: {
  title: string
  subtitle: string
  children: React.ReactNode
  footer: React.ReactNode
}) {
  return (
    <div className="mx-auto flex max-w-md flex-col px-4 py-12 sm:py-16">
      <LogoMark className="mb-6 size-10" />
      <h1 className="text-2xl font-semibold sm:text-3xl">{title}</h1>
      <p className="mt-1.5 text-muted-foreground">{subtitle}</p>
      <div className="mt-8">{children}</div>
      <p className="mt-6 text-center text-sm text-muted-foreground">{footer}</p>
    </div>
  )
}

function PasswordInput(props: React.ComponentProps<typeof Input>) {
  const [visible, setVisible] = useState(false)
  return (
    <div className="relative">
      <Input {...props} type={visible ? 'text' : 'password'} className="pr-10" />
      <button
        type="button"
        onClick={() => setVisible((v) => !v)}
        className="absolute top-1/2 right-2 -translate-y-1/2 rounded-md p-1.5 text-muted-foreground hover:text-foreground"
        aria-label={visible ? 'Hide password' : 'Show password'}
      >
        {visible ? <EyeOff className="size-4" /> : <Eye className="size-4" />}
      </button>
    </div>
  )
}

function FormError({ message }: { message: string | null }) {
  if (!message) return null
  return (
    <div role="alert" className="rounded-lg border border-destructive/30 bg-[oklch(0.97_0.02_27)] px-3 py-2.5 text-sm text-destructive">
      {message}
    </div>
  )
}

function DemoAccounts({ onPick }: { onPick: (email: string) => void }) {
  const config = useQuery({ queryKey: ['meta', 'config'], queryFn: api.meta.config, staleTime: Infinity })
  if (!config.data?.demoAccounts) return null
  const accounts = [
    ['asha@findback.demo', 'Asha · lost a wallet'],
    ['ravi@findback.demo', 'Ravi · found the wallet'],
    ['karthik@findback.demo', 'Karthik · claimed earbuds'],
    ['admin@findback.demo', 'Moderator'],
  ]
  return (
    <div className="mt-6 rounded-xl border border-dashed bg-card p-4">
      <p className="text-sm font-medium">Demo accounts</p>
      <p className="mt-0.5 text-[13px] text-muted-foreground">Fictional people. Password for all: <code className="rounded bg-secondary px-1">findback-demo</code> · <Link className="font-medium text-primary hover:underline" to="/demo">guided tour</Link></p>
      <div className="mt-3 grid grid-cols-2 gap-2">
        {accounts.map(([email, label]) => (
          <button
            key={email}
            type="button"
            onClick={() => onPick(email!)}
            className="rounded-lg border bg-background px-2.5 py-2 text-left text-[13px] hover:bg-secondary"
          >
            {label}
          </button>
        ))}
      </div>
    </div>
  )
}

export function LoginPage() {
  const { user, login } = useAuth()
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const next = safeNext(params.get('next'))
  const [error, setError] = useState<string | null>(null)
  const form = useForm<z.infer<typeof loginSchema>>({
    resolver: zodResolver(loginSchema),
    defaultValues: { email: '', password: '' },
  })

  if (user) return <Navigate to={next} replace />

  const onSubmit = form.handleSubmit(async (values) => {
    setError(null)
    try {
      await login(values.email, values.password)
      navigate(next, { replace: true })
    } catch (e) {
      setError(errorMessage(e))
    }
  })

  return (
    <AuthShell
      title="Welcome back"
      subtitle="Sign in to check your matches, claims and messages."
      footer={<>New to FindBack? <Link className="font-medium text-primary hover:underline" to={`/register${params.get('next') ? `?next=${encodeURIComponent(next)}` : ''}`}>Create an account</Link></>}
    >
      <form onSubmit={onSubmit} noValidate className="flex flex-col gap-4">
        <FormError message={error} />
        <Field label="Email" error={form.formState.errors.email?.message}>
          <Input type="email" autoComplete="email" {...form.register('email')} />
        </Field>
        <Field label="Password" error={form.formState.errors.password?.message}>
          <PasswordInput autoComplete="current-password" {...form.register('password')} />
        </Field>
        <Button type="submit" size="lg" disabled={form.formState.isSubmitting} className="mt-2">
          {form.formState.isSubmitting && <Loader2 className="animate-spin" />}Sign in
        </Button>
      </form>
      <DemoAccounts
        onPick={(email) => {
          form.setValue('email', email)
          form.setValue('password', 'findback-demo')
        }}
      />
    </AuthShell>
  )
}

export function RegisterPage() {
  const { user, register } = useAuth()
  const navigate = useNavigate()
  const [params] = useSearchParams()
  const intent = params.get('intent')
  const next = safeNext(params.get('next'), intent === 'lost' ? '/report/lost' : intent === 'found' ? '/report/found' : '/dashboard')
  const [error, setError] = useState<string | null>(null)
  const form = useForm<z.infer<typeof registerSchema>>({
    resolver: zodResolver(registerSchema),
    defaultValues: { displayName: '', email: '', password: '' },
  })

  if (user) return <Navigate to={next} replace />

  const onSubmit = form.handleSubmit(async (values) => {
    setError(null)
    try {
      await register(values.displayName, values.email, values.password)
      navigate(next, { replace: true })
    } catch (e) {
      if (e instanceof ApiError && e.fieldErrors.length > 0) {
        for (const fe of e.fieldErrors) {
          if (fe.field === 'displayName' || fe.field === 'email' || fe.field === 'password') {
            form.setError(fe.field, { message: fe.message })
          }
        }
      } else {
        setError(errorMessage(e))
      }
    }
  })

  return (
    <AuthShell
      title="Create your account"
      subtitle="Others see only your first name and initial. Your email is never shown."
      footer={<>Already have an account? <Link className="font-medium text-primary hover:underline" to="/login">Sign in</Link></>}
    >
      <form onSubmit={onSubmit} noValidate className="flex flex-col gap-4">
        <FormError message={error} />
        <Field label="Full name" error={form.formState.errors.displayName?.message}>
          <Input autoComplete="name" {...form.register('displayName')} />
        </Field>
        <Field label="Email" error={form.formState.errors.email?.message}>
          <Input type="email" autoComplete="email" {...form.register('email')} />
        </Field>
        <Field label="Password" hint="At least 8 characters." error={form.formState.errors.password?.message}>
          <PasswordInput autoComplete="new-password" {...form.register('password')} />
        </Field>
        <Button type="submit" size="lg" disabled={form.formState.isSubmitting} className="mt-2">
          {form.formState.isSubmitting && <Loader2 className="animate-spin" />}Create account
        </Button>
      </form>
    </AuthShell>
  )
}
