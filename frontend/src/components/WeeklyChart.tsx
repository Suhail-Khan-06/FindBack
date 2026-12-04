import { useState } from 'react'
import { Button } from '@/components/ui/button'
import { niceTicks } from '@/lib/chart'
import { formatDate } from '@/lib/format'

export interface WeeklyPoint {
  weekStart: string
  reports: number
  recoveries: number
}

// Validated with the dataviz palette checker on white: lightness band, chroma, CVD ΔE 19.6, contrast ≥ 3:1.
const SERIES = [
  { key: 'reports', label: 'Reports filed', color: '#00897b' },
  { key: 'recoveries', label: 'Items returned', color: '#6a4ce2' },
] as const

const HEIGHT = 160

/** Grouped bars per week with hover/focus tooltips, a legend and a table view (values never colour-only). */
export function WeeklyChart({ data }: { data: WeeklyPoint[] }) {
  const [active, setActive] = useState<number | null>(null)
  const [asTable, setAsTable] = useState(false)
  const max = Math.max(1, ...data.map((d) => Math.max(d.reports, d.recoveries)))
  const ticks = niceTicks(max)
  const top = ticks[ticks.length - 1]!

  return (
    <div>
      <div className="mb-4 flex flex-wrap items-center justify-between gap-3">
        <ul className="flex gap-4 text-[13px] text-muted-foreground" aria-label="Legend">
          {SERIES.map((s) => (
            <li key={s.key} className="flex items-center gap-1.5">
              <span className="size-2.5 rounded-[3px]" style={{ background: s.color }} />
              {s.label}
            </li>
          ))}
        </ul>
        <Button variant="ghost" size="sm" onClick={() => setAsTable((t) => !t)} aria-pressed={asTable}>
          {asTable ? 'Show chart' : 'Show as table'}
        </Button>
      </div>

      {asTable ? (
        <table className="w-full text-sm">
          <caption className="sr-only">Reports filed and items returned per week</caption>
          <thead>
            <tr className="border-b text-left text-muted-foreground">
              <th className="py-2 font-medium">Week of</th>
              <th className="py-2 text-right font-medium">Reports filed</th>
              <th className="py-2 text-right font-medium">Items returned</th>
            </tr>
          </thead>
          <tbody>
            {data.map((d) => (
              <tr key={d.weekStart} className="border-b last:border-0">
                <td className="py-2">{formatDate(d.weekStart)}</td>
                <td className="py-2 text-right tabular-nums">{d.reports}</td>
                <td className="py-2 text-right tabular-nums">{d.recoveries}</td>
              </tr>
            ))}
          </tbody>
        </table>
      ) : (
        <div className="grid grid-cols-[28px_1fr] gap-2">
          <div className="relative text-right text-[11px] text-muted-foreground tabular-nums" style={{ height: HEIGHT }} aria-hidden="true">
            {ticks.map((t) => (
              <span key={t} className="absolute right-0 -translate-y-1/2" style={{ top: HEIGHT - (t / top) * HEIGHT }}>{t}</span>
            ))}
          </div>
          <div>
            <div className="relative" style={{ height: HEIGHT }}>
              {ticks.map((t) => (
                <div key={t} className="absolute inset-x-0 border-t border-border/70" style={{ top: HEIGHT - (t / top) * HEIGHT }} aria-hidden="true" />
              ))}
              <div className="absolute inset-0 flex items-end justify-around" role="list" aria-label="Weekly activity">
                {data.map((d, i) => (
                  <div
                    key={d.weekStart}
                    role="listitem"
                    tabIndex={0}
                    aria-label={`Week of ${formatDate(d.weekStart)}: ${d.reports} reports filed, ${d.recoveries} items returned`}
                    onPointerEnter={() => setActive(i)}
                    onPointerLeave={() => setActive((a) => (a === i ? null : a))}
                    onFocus={() => setActive(i)}
                    onBlur={() => setActive((a) => (a === i ? null : a))}
                    className="relative flex h-full flex-1 items-end justify-center gap-[2px] rounded-md outline-offset-0 hover:bg-secondary/50 focus-visible:bg-secondary/50"
                  >
                    {SERIES.map((s) => (
                      <span
                        key={s.key}
                        className="w-[min(14px,30%)] rounded-t-[4px] transition-opacity"
                        style={{
                          height: `${(d[s.key] / top) * 100}%`,
                          minHeight: d[s.key] > 0 ? 2 : 0,
                          background: s.color,
                          opacity: active === null || active === i ? 1 : 0.45,
                        }}
                      />
                    ))}
                    {active === i && (
                      <div className="pointer-events-none absolute bottom-full left-1/2 z-10 mb-2 w-max -translate-x-1/2 rounded-lg border bg-popover px-3 py-2 text-xs shadow-lg">
                        <p className="mb-1 text-muted-foreground">Week of {formatDate(d.weekStart)}</p>
                        {SERIES.map((s) => (
                          <p key={s.key} className="flex items-center gap-2">
                            <span className="h-0.5 w-3 rounded" style={{ background: s.color }} />
                            <strong className="font-semibold tabular-nums">{d[s.key]}</strong>
                            <span className="text-muted-foreground">{s.label.toLowerCase()}</span>
                          </p>
                        ))}
                      </div>
                    )}
                  </div>
                ))}
              </div>
            </div>
            <div className="mt-2 flex justify-around text-[11px] text-muted-foreground" aria-hidden="true">
              {data.map((d, i) => (
                <span key={d.weekStart} className="flex-1 text-center">
                  {i === data.length - 1 ? 'This wk' : formatShort(d.weekStart)}
                </span>
              ))}
            </div>
          </div>
        </div>
      )}
    </div>
  )
}

function formatShort(isoDate: string): string {
  return new Intl.DateTimeFormat('en-IN', { day: 'numeric', month: 'short', timeZone: 'UTC' }).format(new Date(isoDate))
}
