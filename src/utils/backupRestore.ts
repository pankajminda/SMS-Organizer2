import { CustomRule, SmsMessage, ThreadMeta } from '../types/sms';
import { classifySmsMessage } from './smsParser';

function escapeXml(value: string): string {
  return value
    .replace(/&/g, '&amp;')
    .replace(/"/g, '&quot;')
    .replace(/'/g, '&apos;')
    .replace(/</g, '&lt;')
    .replace(/>/g, '&gt;');
}

/**
 * Exports SMS messages in standard Android "SMS Backup & Restore" XML format
 * so users can migrate seamlessly between Android devices and Sift SMS.
 */
export function exportToAndroidXml(messages: SmsMessage[]): string {
  const sorted = [...messages].sort((a, b) => a.timestamp - b.timestamp);
  const rows = sorted
    .map((m) => {
      const type = m.direction === 'outgoing' ? '2' : '1';
      const read = m.read ? '1' : '0';
      return `  <sms protocol="0" address="${escapeXml(m.senderId)}" date="${m.timestamp}" type="${type}" subject="null" body="${escapeXml(m.body)}" read="${read}" contact_name="${escapeXml(m.senderName)}" />`;
    })
    .join('\n');

  return `<?xml version='1.0' encoding='UTF-8' standalone='yes' ?>\n<smses count="${sorted.length}">\n${rows}\n</smses>`;
}

export function exportToJson(
  messages: SmsMessage[],
  threadMeta: Record<string, ThreadMeta>,
  rules: CustomRule[]
): string {
  return JSON.stringify(
    {
      format: 'sift-sms-backup-v1',
      exportedAt: new Date().toISOString(),
      messages,
      threadMeta,
      rules,
    },
    null,
    2
  );
}

/**
 * Parses either an Android SMS Backup & Restore XML file or a Sift SMS JSON backup.
 */
export function importBackupContent(
  rawText: string,
  customRules: CustomRule[]
): { messages: SmsMessage[]; format: 'xml' | 'json'; count: number } {
  const trimmed = rawText.trim();

  if (trimmed.startsWith('{')) {
    const parsed = JSON.parse(trimmed);
    if (!Array.isArray(parsed.messages)) {
      throw new Error('Invalid JSON backup: missing messages array.');
    }
    const reParsed: SmsMessage[] = parsed.messages.map((m: Partial<SmsMessage>, idx: number) =>
      classifySmsMessage(
        {
          id: m.id || `imp-json-${Date.now()}-${idx}`,
          senderId: m.senderId || 'Unknown',
          senderName: m.senderName,
          body: m.body || '',
          timestamp: typeof m.timestamp === 'number' ? m.timestamp : Date.now(),
          direction: m.direction === 'outgoing' ? 'outgoing' : 'incoming',
          read: m.read ?? true,
          starred: m.starred ?? false,
          simSlot: m.simSlot === 2 ? 2 : 1,
        },
        customRules
      )
    );
    return { messages: reParsed, format: 'json', count: reParsed.length };
  }

  if (trimmed.startsWith('<')) {
    const parser = new DOMParser();
    const doc = parser.parseFromString(trimmed, 'text/xml');
    const smsNodes = Array.from(doc.getElementsByTagName('sms'));
    if (smsNodes.length === 0) {
      throw new Error('No <sms> entries found in XML file.');
    }

    const imported: SmsMessage[] = smsNodes.map((node, idx) => {
      const address = node.getAttribute('address') || 'Unknown';
      const contactName = node.getAttribute('contact_name');
      const body = node.getAttribute('body') || '';
      const dateAttr = parseInt(node.getAttribute('date') || '', 10);
      const typeAttr = node.getAttribute('type');
      const readAttr = node.getAttribute('read');

      const trimmedContact = contactName?.trim();
      const isRealContactName =
        Boolean(trimmedContact) &&
        trimmedContact !== '(Unknown)' &&
        trimmedContact !== address.trim() &&
        /[A-Za-z]/.test(trimmedContact!);

      return classifySmsMessage(
        {
          id: `imp-xml-${Date.now()}-${idx}`,
          senderId: address,
          senderName: isRealContactName ? trimmedContact : undefined,
          body,
          timestamp: Number.isFinite(dateAttr) ? dateAttr : Date.now(),
          direction: typeAttr === '2' ? 'outgoing' : 'incoming',
          read: readAttr !== '0',
          simSlot: 1,
        },
        customRules
      );
    });

    return { messages: imported, format: 'xml', count: imported.length };
  }

  throw new Error('Unsupported file format. Please upload an Android SMS Backup XML or Sift JSON file.');
}

export function triggerFileDownload(filename: string, content: string, mimeType: string): void {
  const blob = new Blob([content], { type: mimeType });
  const url = URL.createObjectURL(blob);
  const link = document.createElement('a');
  link.href = url;
  link.download = filename;
  document.body.appendChild(link);
  link.click();
  document.body.removeChild(link);
  URL.revokeObjectURL(url);
}
