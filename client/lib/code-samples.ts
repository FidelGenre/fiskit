import { PUBLIC_API_URL } from "@/lib/public-api";

/** Languages shown in the code tabs, in tab order. */
export const SAMPLE_LANGUAGES = ["curl", "node", "python", "php"] as const;
export type SampleLanguage = (typeof SAMPLE_LANGUAGES)[number];
export const SAMPLE_LABELS: Record<SampleLanguage, string> = { curl: "curl", node: "Node.js", python: "Python", php: "PHP" };

export type Samples = Record<SampleLanguage, string>;
type Json = string | number | boolean | null | Json[] | { [key: string]: Json };

type Style = { unit: string; open: string; close: string; listOpen: string; listClose: string; nil: string; pair: (k: string, v: string) => string };

/** Renders a value as source code in the language that `style` describes. */
function render(value: Json, level: number, style: Style): string {
  const pad = (n: number) => style.unit.repeat(n);
  if (value === null) return style.nil;
  if (typeof value === "string") return JSON.stringify(value);
  if (typeof value === "number" || typeof value === "boolean") return String(value);
  if (Array.isArray(value)) {
    const items = value.map((item) => `${pad(level + 1)}${render(item, level + 1, style)},`);
    return `${style.listOpen}\n${items.join("\n")}\n${pad(level)}${style.listClose}`;
  }
  const entries = Object.entries(value).map(([k, v]) => `${pad(level + 1)}${style.pair(k, render(v, level + 1, style))},`);
  return `${style.open}\n${entries.join("\n")}\n${pad(level)}${style.close}`;
}

const js: Style = { unit: "  ", open: "{", close: "}", listOpen: "[", listClose: "]", nil: "null", pair: (k, v) => `${k}: ${v}` };
const py: Style = { unit: "    ", open: "{", close: "}", listOpen: "[", listClose: "]", nil: "None", pair: (k, v) => `"${k}": ${v}` };
const php: Style = { unit: "    ", open: "[", close: "]", listOpen: "[", listClose: "]", nil: "null", pair: (k, v) => `'${k}' => ${v}` };

/** POST /v1/invoices in every language. */
export function createInvoiceSamples(body: Json, idempotencyKey: string): Samples {
  const url = `${PUBLIC_API_URL}/v1/invoices`;
  return {
    curl: `curl ${url} \\
  -H "Authorization: Bearer $FISKIT_API_KEY" \\
  -H "Idempotency-Key: ${idempotencyKey}" \\
  -H "Content-Type: application/json" \\
  -d '${JSON.stringify(body, null, 2).replace(/\n/g, "\n  ")}'`,
    node: `const response = await fetch("${url}", {
  method: "POST",
  headers: {
    Authorization: \`Bearer \${process.env.FISKIT_API_KEY}\`,
    "Idempotency-Key": "${idempotencyKey}",
    "Content-Type": "application/json",
  },
  body: JSON.stringify(${render(body, 1, js)}),
});
const invoice = await response.json();
console.log(invoice.status, invoice.cae);`,
    python: `import os
import requests

response = requests.post(
    "${url}",
    headers={
        "Authorization": f"Bearer {os.environ['FISKIT_API_KEY']}",
        "Idempotency-Key": "${idempotencyKey}",
    },
    json=${render(body, 1, py)},
    timeout=60,
)
invoice = response.json()
print(invoice["status"], invoice.get("cae"))`,
    php: `<?php
$ch = curl_init('${url}');
curl_setopt_array($ch, [
    CURLOPT_POST => true,
    CURLOPT_RETURNTRANSFER => true,
    CURLOPT_HTTPHEADER => [
        'Authorization: Bearer ' . getenv('FISKIT_API_KEY'),
        'Idempotency-Key: ${idempotencyKey}',
        'Content-Type: application/json',
    ],
    CURLOPT_POSTFIELDS => json_encode(${render(body, 1, php)}),
]);
$invoice = json_decode(curl_exec($ch), true);
echo $invoice['status'] . ' ' . ($invoice['cae'] ?? '');`,
  };
}

/** GET /v1/invoices/{id} in every language. */
export function getInvoiceSamples(id: string): Samples {
  const url = `${PUBLIC_API_URL}/v1/invoices/${id}`;
  return {
    curl: `curl ${url} \\
  -H "Authorization: Bearer $FISKIT_API_KEY"`,
    node: `const response = await fetch("${url}", {
  headers: { Authorization: \`Bearer \${process.env.FISKIT_API_KEY}\` },
});
const invoice = await response.json();`,
    python: `invoice = requests.get(
    "${url}",
    headers={"Authorization": f"Bearer {os.environ['FISKIT_API_KEY']}"},
    timeout=30,
).json()`,
    php: `<?php
$ch = curl_init('${url}');
curl_setopt_array($ch, [
    CURLOPT_RETURNTRANSFER => true,
    CURLOPT_HTTPHEADER => ['Authorization: Bearer ' . getenv('FISKIT_API_KEY')],
]);
$invoice = json_decode(curl_exec($ch), true);`,
  };
}

/** The example bodies used across the docs. */
export const SAMPLE_BODIES = {
  /** The minimum: the API fills in the final consumer, products and the default point of sale. */
  invoiceC: {
    voucher_type: "invoice_c",
    amounts: { total: 1500 },
  },
  invoiceB: {
    voucher_type: "invoice_b",
    receiver: { document_type: "dni", document_number: 30123456 },
    amounts: { total: 121, vat_rate: "21" },
  },
  invoiceAServices: {
    voucher_type: "invoice_a",
    concept: "services",
    receiver: { document_type: "cuit", document_number: 30712345671, vat_condition_id: 1 },
    amounts: { total: 1210, vat_rate: "21" },
    service_period: { from: "2026-11-01", to: "2026-11-30", payment_due_date: "2026-12-10" },
  },
  creditNoteC: {
    voucher_type: "credit_note_c",
    amounts: { total: 1500 },
    associated_vouchers: [{ voucher_type: "invoice_c", point_of_sale: 1, number: 1 }],
  },
  /** Every field sent explicitly: full control, for example with several VAT rates. */
  invoiceBDetailed: {
    point_of_sale: 1,
    voucher_type: "invoice_b",
    concept: "products",
    receiver: { document_type: "dni", document_number: 30123456, vat_condition_id: 5 },
    amounts: { total: 231.5, net: 200, vat: 31.5 },
    vat_breakdown: [
      { rate: "21", taxable_base: 100, amount: 21 },
      { rate: "10.5", taxable_base: 100, amount: 10.5 },
    ],
  },
} satisfies Record<string, Json>;

/** A small service file that issues the invoice of a sale, as it would live in the client's backend. */
export function serviceSamples(): Samples {
  const url = `${PUBLIC_API_URL}/v1/invoices`;
  return {
    curl: `# fiskit.sh: issues the invoice of a sale from a script or a cron job
# Usage: ./fiskit.sh <sale-id> <total>
curl ${url} \\
  -H "Authorization: Bearer $FISKIT_API_KEY" \\
  -H "Idempotency-Key: sale-$1" \\
  -H "Content-Type: application/json" \\
  -d "{\\"voucher_type\\": \\"invoice_c\\", \\"amounts\\": {\\"total\\": $2}}"`,
    node: `// src/services/fiskit.js
const FISKIT_URL = "${url}";

/** Issues the invoice of a paid sale. Retrying with the same sale never duplicates it. */
export async function issueInvoice(sale) {
  const response = await fetch(FISKIT_URL, {
    method: "POST",
    headers: {
      Authorization: \`Bearer \${process.env.FISKIT_API_KEY}\`,
      "Idempotency-Key": \`sale-\${sale.id}\`,
      "Content-Type": "application/json",
    },
    body: JSON.stringify({
      voucher_type: "invoice_c",
      amounts: { total: sale.total },
    }),
  });
  const invoice = await response.json();
  if (!response.ok) throw new Error(invoice.error.message);
  return invoice; // status "authorized" has number and cae; "pending" is finished in the background
}

// When the payment is confirmed:
//   const invoice = await issueInvoice(sale);
//   await db.sales.update(sale.id, { invoiceId: invoice.id, cae: invoice.cae });`,
    python: `# billing/fiskit.py
import os
import requests

FISKIT_URL = "${url}"


def issue_invoice(sale):
    """Issues the invoice of a paid sale. Retrying with the same sale never duplicates it."""
    response = requests.post(
        FISKIT_URL,
        headers={
            "Authorization": f"Bearer {os.environ['FISKIT_API_KEY']}",
            "Idempotency-Key": f"sale-{sale.id}",
        },
        json={
            "voucher_type": "invoice_c",
            "amounts": {"total": float(sale.total)},
        },
        timeout=60,
    )
    invoice = response.json()
    if not response.ok:
        raise RuntimeError(invoice["error"]["message"])
    return invoice  # status "authorized" has number and cae; "pending" is finished in the background


# When the payment is confirmed:
#   invoice = issue_invoice(sale)
#   sale.invoice_id, sale.cae = invoice["id"], invoice.get("cae")
#   sale.save()`,
    php: `<?php
// app/Services/FiskitService.php

class FiskitService
{
    private const URL = '${url}';

    /** Issues the invoice of a paid sale. Retrying with the same sale never duplicates it. */
    public function issueInvoice(int $saleId, float $total): array
    {
        $ch = curl_init(self::URL);
        curl_setopt_array($ch, [
            CURLOPT_POST => true,
            CURLOPT_RETURNTRANSFER => true,
            CURLOPT_TIMEOUT => 60,
            CURLOPT_HTTPHEADER => [
                'Authorization: Bearer ' . getenv('FISKIT_API_KEY'),
                'Idempotency-Key: sale-' . $saleId,
                'Content-Type: application/json',
            ],
            CURLOPT_POSTFIELDS => json_encode([
                'voucher_type' => 'invoice_c',
                'amounts' => ['total' => $total],
            ]),
        ]);
        $invoice = json_decode(curl_exec($ch), true);
        if (curl_getinfo($ch, CURLINFO_HTTP_CODE) >= 400) {
            throw new RuntimeException($invoice['error']['message']);
        }
        return $invoice; // status "authorized" has number and cae; "pending" is finished in the background
    }
}

// When the payment is confirmed:
//   $invoice = (new FiskitService())->issueInvoice($sale->id, $sale->total);
//   $sale->update(['invoice_id' => $invoice['id'], 'cae' => $invoice['cae'] ?? null]);`,
  };
}
