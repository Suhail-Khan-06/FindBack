import { Link } from 'react-router'
import { ArrowRight, SearchX, Sparkles } from 'lucide-react'
import { PageHeader } from '@/components/States'

export default function ReportChooserPage() {
  const options = [
    {
      to: '/report/lost',
      icon: SearchX,
      title: 'I lost something',
      body: 'Describe it and we’ll show you items that have been handed in — and notify you when a likely match appears.',
      tone: 'bg-lost-soft text-lost-ink',
    },
    {
      to: '/report/found',
      icon: Sparkles,
      title: 'I found something',
      body: 'List it with a private question only the owner can answer. You decide who gets it back.',
      tone: 'bg-found-soft text-found-ink',
    },
  ]
  return (
    <div className="mx-auto max-w-3xl px-4 py-10 sm:px-6">
      <PageHeader title="What happened?" description="Choose one to start a report. It takes about a minute." />
      <div className="grid gap-4 sm:grid-cols-2">
        {options.map((o) => (
          <Link key={o.to} to={o.to} className="group rounded-2xl border bg-card p-6 shadow-xs transition hover:-translate-y-0.5 hover:shadow-md">
            <span className={`flex size-12 items-center justify-center rounded-xl ${o.tone}`}><o.icon className="size-6" /></span>
            <h2 className="mt-5 text-xl font-semibold">{o.title}</h2>
            <p className="mt-2 text-sm text-muted-foreground">{o.body}</p>
            <span className="mt-5 inline-flex items-center gap-1 text-sm font-medium text-primary">
              Start <ArrowRight className="size-4 transition group-hover:translate-x-0.5" />
            </span>
          </Link>
        ))}
      </div>
    </div>
  )
}
