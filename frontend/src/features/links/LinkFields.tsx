import type { Ref } from 'react'

import { TextField } from '../../components/TextField'
import { ALIAS_MAX_LENGTH, type LinkField, type LinkProblems, type LinkValues, TITLE_MAX_LENGTH } from './linkValues'

interface LinkFieldsProps {
  values: LinkValues
  problems: LinkProblems
  readOnly: boolean
  onChange: (field: LinkField, value: string) => void
  /** Only for a new link: the alias of an existing one does not change, as its address may have been shared. */
  withAlias?: boolean
  aliasRef?: Ref<HTMLInputElement>
  titleRef?: Ref<HTMLInputElement>
  expiresAtRef?: Ref<HTMLInputElement>
}

/** The optional fields of a link. */
export function LinkFields({
  values,
  problems,
  readOnly,
  onChange,
  withAlias,
  aliasRef,
  titleRef,
  expiresAtRef,
}: LinkFieldsProps) {
  const field = (name: LinkField) => ({
    value: values[name],
    error: problems[name],
    readOnly,
    onChange: (event: { target: { value: string } }) => onChange(name, event.target.value),
  })

  return (
    <div className="grid gap-3 sm:grid-cols-2">
      {withAlias && (
        <TextField
          {...field('alias')}
          ref={aliasRef}
          label="Alias"
          hint="O final do link curto. Sem ele, o código é gerado. Não muda depois, e maiúsculas fazem diferença."
          autoComplete="off"
          autoCapitalize="none"
          spellCheck={false}
          maxLength={ALIAS_MAX_LENGTH}
        />
      )}
      <TextField
        {...field('title')}
        ref={titleRef}
        label="Título"
        hint="Só você vê. Ajuda a encontrar o link na busca."
        autoComplete="off"
        maxLength={TITLE_MAX_LENGTH}
      />
      <TextField
        {...field('expiresAt')}
        ref={expiresAtRef}
        label="Expira em"
        hint="No seu horário local. Sem data, o link não expira."
        type="datetime-local"
        // Without it, the year accepts six digits.
        max="9999-12-31T23:59"
      />
    </div>
  )
}
