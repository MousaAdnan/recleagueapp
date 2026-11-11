import { useState } from 'react';
import { copyText, whatsappLink } from '../share';

/** "Copy" and "WhatsApp" buttons for a ready-made message. */
export default function ShareButtons({ text, label = 'Copy for WhatsApp' }: { text: string; label?: string }) {
  const [copied, setCopied] = useState(false);

  async function handleCopy() {
    if (await copyText(text)) {
      setCopied(true);
      setTimeout(() => setCopied(false), 2000);
    }
  }

  return (
    <div className="flex items-center gap-2">
      <button onClick={handleCopy} className="btn-outline text-[11px] py-[5px]">
        {copied ? '✓ Copied' : label}
      </button>
      <a
        href={whatsappLink(text)}
        target="_blank"
        rel="noopener noreferrer"
        className="text-[11px] font-semibold underline-offset-2 hover:underline"
        style={{ color: 'var(--pitch-mid)' }}
      >
        Open in WhatsApp
      </a>
    </div>
  );
}
