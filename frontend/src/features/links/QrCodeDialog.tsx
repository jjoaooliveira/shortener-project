import { QRCodeCanvas } from 'qrcode.react'
import { useRef, useState } from 'react'

import type { ShortLink } from '../../api/client'
import { Button } from '../../components/Button'
import { Dialog } from '../../components/Dialog'

interface QrCodeDialogProps {
  /** The dialog is open while there is one. */
  link?: ShortLink
  onClose: () => void
}

/** The code is drawn here, so the address is not sent to any service. */
export function QrCodeDialog({ link, onClose }: QrCodeDialogProps) {
  return (
    <Dialog open={link !== undefined} onClose={onClose} title="QR code">
      {link && <QrCode link={link} onClose={onClose} />}
    </Dialog>
  )
}

function QrCode({ link, onClose }: { link: ShortLink; onClose: () => void }) {
  const canvasRef = useRef<HTMLCanvasElement>(null)
  const [failed, setFailed] = useState(false)
  const url = link._links.short?.href ?? ''

  function download() {
    setFailed(false)
    canvasRef.current?.toBlob((image) => {
      if (!image) {
        setFailed(true)
        return
      }
      const address = URL.createObjectURL(image)
      const anchor = document.createElement('a')
      anchor.href = address
      anchor.download = `qrcode-${link.code}.png`
      anchor.click()
      // Later, because the browser may still be starting to read it.
      setTimeout(() => URL.revokeObjectURL(address), 10_000)
    })
  }

  return (
    <>
      {/* Drawn large, for printing, and shown smaller. The margin is part of the standard. */}
      <QRCodeCanvas
        ref={canvasRef}
        value={url}
        size={1024}
        marginSize={4}
        level="M"
        role="img"
        aria-label={`QR code de ${url}`}
        style={{ width: '100%', maxWidth: '16rem', height: 'auto' }}
        className="mx-auto"
      />
      <p className="mt-3 text-center wrap-anywhere">{url}</p>
      {failed && (
        <p role="alert" className="mt-3 text-danger">
          Não foi possível gerar a imagem. Tente de novo.
        </p>
      )}
      <div className="mt-5 flex flex-wrap justify-end gap-2">
        <Button variant="secondary" onClick={onClose}>
          Fechar
        </Button>
        <Button onClick={download}>Baixar PNG</Button>
      </div>
    </>
  )
}
