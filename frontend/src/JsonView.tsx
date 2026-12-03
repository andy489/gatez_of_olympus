import { useState } from 'react'

type JsonValue = string | number | boolean | null | JsonValue[] | { [k: string]: JsonValue }

function isInlineArray(val: unknown): val is (string | number | boolean | null)[] {
  return (
    Array.isArray(val) &&
    val.length > 0 &&
    val.every(v => typeof v !== 'object' || v === null)
  )
}

// object where every value is a primitive — renders on one line: { "k": v, ... }
function isInlineObject(val: unknown): val is Record<string, string | number | boolean | null> {
  if (typeof val !== 'object' || val === null || Array.isArray(val)) return false
  return Object.values(val).every(v => typeof v !== 'object' || v === null)
}

function InlineArray({ items }: { items: (string | number | boolean | null)[] }) {
  return (
    <span className="jv-inline-arr">
      {'['}
      {items.map((v, i) => (
        <span key={i}>
          <span className={`jv-${typeof v}`}>{JSON.stringify(v)}</span>
          {i < items.length - 1 && <span className="jv-comma">, </span>}
        </span>
      ))}
      {']'}
    </span>
  )
}

function InlineObject({ obj }: { obj: Record<string, string | number | boolean | null> }) {
  const entries = Object.entries(obj)
  return (
    <span className="jv-inline-arr">
      {'{'}
      {entries.map(([k, v], i) => (
        <span key={k}>
          <span className="jv-key">"{k}"</span>
          <span className="jv-colon">: </span>
          <span className={`jv-${typeof v}`}>{JSON.stringify(v)}</span>
          {i < entries.length - 1 && <span className="jv-comma">, </span>}
        </span>
      ))}
      {'}'}
    </span>
  )
}

interface NodeProps {
  value: JsonValue
  depth: number
  comma?: boolean
  fieldKey?: string   // parent key name, for special rendering hints
}

function JsonNode({ value, depth, comma, fieldKey }: NodeProps) {
  const [open, setOpen] = useState(depth < 3)

  const trail = comma ? <span className="jv-comma">,</span> : null

  if (value === null) return <><span className="jv-null">null</span>{trail}</>
  if (typeof value === 'boolean') return <><span className="jv-boolean">{String(value)}</span>{trail}</>
  if (typeof value === 'number') return <><span className="jv-number">{value}</span>{trail}</>
  if (typeof value === 'string') return <><span className="jv-string">"{value}"</span>{trail}</>

  const isReelSet = fieldKey === 'reelSet'

  // reelSet: each reel on its own scrollable row
  if (isReelSet && Array.isArray(value)) {
    return (
      <span className="jv-node">
        <span className="jv-brace">{'['}</span>
        <div className="jv-block">
          {(value as JsonValue[]).map((row, i) => (
            <div key={i} className="jv-reel-row">
              {isInlineArray(row)
                ? <><span className="jv-scroll-wrap"><InlineArray items={row} /></span>{i < (value as JsonValue[]).length - 1 && <span className="jv-comma">,</span>}</>
                : <JsonNode value={row} depth={depth + 1} comma={i < (value as JsonValue[]).length - 1} />
              }
            </div>
          ))}
        </div>
        <span className="jv-brace">{']'}</span>{trail}
      </span>
    )
  }

  // reel strip array-of-arrays: render on one scrollable row (only for the "reelSet" key)
  if (isInlineArray(value)) return <><InlineArray items={value} />{trail}</>

  // payTable per-symbol entry: { "8": 10, "10": 20 } → one line
  if (isInlineObject(value)) return <><InlineObject obj={value} />{trail}</>

  if (Array.isArray(value)) {
    if (value.length === 0) return <><span className="jv-brace">{'[]'}</span>{trail}</>
    return (
      <span className="jv-node">
        <button className="jv-toggle" onClick={() => setOpen(o => !o)}>
          {open ? '▾' : '▸'}
        </button>
        <span className="jv-brace">{'['}</span>
        {!open && (
          <span className="jv-collapsed" onClick={() => setOpen(true)}>
            {value.length} items
          </span>
        )}
        {open && (
          <div className="jv-block">
            {value.map((item, i) => (
              <div key={i} className="jv-row">
                <JsonNode value={item as JsonValue} depth={depth + 1} comma={i < value.length - 1} />
              </div>
            ))}
          </div>
        )}
        <span className="jv-brace">{']'}</span>{trail}
      </span>
    )
  }

  // object
  const entries = Object.entries(value as Record<string, JsonValue>)
  if (entries.length === 0) return <><span className="jv-brace">{'{}'}</span>{trail}</>

  return (
    <span className="jv-node">
      <button className="jv-toggle" onClick={() => setOpen(o => !o)}>
        {open ? '▾' : '▸'}
      </button>
      <span className="jv-brace">{'{'}</span>
      {!open && (
        <span className="jv-collapsed" onClick={() => setOpen(true)}>
          {entries.length} keys
        </span>
      )}
      {open && (
        <div className="jv-block">
          {entries.map(([k, v], i) => (
            <div key={k} className="jv-row">
              <span className="jv-key">"{k}"</span>
              <span className="jv-colon">: </span>
              <JsonNode value={v} depth={depth + 1} comma={i < entries.length - 1} fieldKey={k} />
            </div>
          ))}
        </div>
      )}
      <span className="jv-brace">{'}'}</span>{trail}
    </span>
  )
}

// Formats JSON.stringify output so flat primitive arrays and 2D arrays stay on one line
function formatRaw(data: unknown): string {
  const json = JSON.stringify(data, null, 2)
  const step1 = json.replace(
    /\[\s*((?:(?:"[^"]*"|true|false|null|-?\d+(?:\.\d+)?),?\s*)*)\]/g,
    (_, inner) => `[${inner.replace(/\s+/g, ' ').trim()}]`
  )
  const step2 = step1.replace(
    /\[\s*((?:\[[^\]]*\],?\s*)*)\]/g,
    (_, inner) => `[${inner.replace(/\s+/g, ' ').trim()}]`
  )
  return step2
}

export function JsonView({ data, raw }: { data: unknown; raw?: boolean }) {
  if (raw) {
    return (
      <pre className="jv-root jv-raw">
        {formatRaw(data)}
      </pre>
    )
  }
  return (
    <div className="jv-root">
      <JsonNode value={data as JsonValue} depth={0} />
    </div>
  )
}
