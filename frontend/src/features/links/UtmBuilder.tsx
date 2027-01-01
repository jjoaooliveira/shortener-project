import { useId, useState } from 'react'

import { Disclosure } from '../../components/Disclosure'
import { isHttpUrl } from '../../components/httpUrl'
import { TextField } from '../../components/TextField'
import { applyUtm, readUtm, type UtmName, utmFields } from './utm'

interface UtmBuilderProps {
  address: string
  /** Receives the address with the parameters, as they are typed. */
  onChange: (address: string) => void
  readOnly: boolean
}

/** Campaign parameters for the destination. Lives inside the form of a link, so it is not a form itself. */
export function UtmBuilder({ address, onChange, readOnly }: UtmBuilderProps) {
  const [open, setOpen] = useState(false)
  return (
    <Disclosure label="Parâmetros de campanha (UTM)" open={open} onToggle={setOpen}>
      <UtmFields address={address} onChange={onChange} readOnly={readOnly} />
    </Disclosure>
  )
}

// The address is the only state: with values kept here, a person could send the link before they got to it.
function UtmFields({ address, onChange, readOnly }: UtmBuilderProps) {
  const noticeId = useId()
  const values = readUtm(address)
  const ready = isHttpUrl(address.trim())

  function change(name: UtmName, value: string) {
    onChange(applyUtm(address.trim(), { ...values, [name]: value }))
  }

  return (
    <div
      role="group"
      aria-label="Parâmetros de campanha"
      aria-describedby={ready ? undefined : noticeId}
      className="rounded-md border border-line p-3"
    >
      {!ready && (
        <p id={noticeId} className="mb-3 text-sm text-muted">
          Preencha antes um endereço de destino completo.
        </p>
      )}
      <div className="grid gap-3 sm:grid-cols-2">
        {utmFields.map(({ name, label, hint }) => (
          <TextField
            key={name}
            label={label}
            hint={hint}
            autoComplete="off"
            value={values[name]}
            readOnly={readOnly || !ready}
            onChange={(event) => change(name, event.target.value)}
            onBlur={() => {
              // Not while typing, or it would be impossible to write two words.
              if (values[name] !== values[name].trim()) {
                change(name, values[name].trim())
              }
            }}
          />
        ))}
      </div>
    </div>
  )
}
