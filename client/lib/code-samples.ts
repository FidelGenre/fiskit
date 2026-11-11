import { PUBLIC_API_URL } from "@/lib/public-api";

/** Languages shown in the code tabs, in tab order. */
export const SAMPLE_LANGUAGES = ["curl", "node", "python", "php", "csharp", "java", "go"] as const;
export type SampleLanguage = (typeof SAMPLE_LANGUAGES)[number];
export const SAMPLE_LABELS: Record<SampleLanguage, string> = {
  curl: "curl",
  node: "Node.js",
  python: "Python",
  php: "PHP",
  csharp: "C#",
  java: "Java",
  go: "Go",
};

/** Go only has the library sample for now; tab groups without it simply do not show the tab. */
export type Samples = Record<Exclude<SampleLanguage, "go">, string> & { go?: string };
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
    csharp: csharpCreate(url, body, idempotencyKey),
    java: javaCreate(url, body, idempotencyKey),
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
    csharp: csharpGet(url),
    java: javaGet(url),
  };
}

/** GET /v1/invoices/{id}/pdf, saved to a file, in every language. */
export function getInvoicePdfSamples(id: string): Samples {
  const url = `${PUBLIC_API_URL}/v1/invoices/${id}/pdf`;
  return {
    curl: `curl ${url} \\
  -H "Authorization: Bearer $FISKIT_API_KEY" \\
  -o factura.pdf`,
    node: `import { writeFile } from "node:fs/promises";

const response = await fetch("${url}", {
  headers: { Authorization: \`Bearer \${process.env.FISKIT_API_KEY}\` },
});
await writeFile("factura.pdf", Buffer.from(await response.arrayBuffer()));`,
    python: `pdf = requests.get(
    "${url}",
    headers={"Authorization": f"Bearer {os.environ['FISKIT_API_KEY']}"},
    timeout=30,
)
pdf.raise_for_status()
open("factura.pdf", "wb").write(pdf.content)`,
    php: `<?php
$ch = curl_init('${url}');
curl_setopt_array($ch, [
    CURLOPT_RETURNTRANSFER => true,
    CURLOPT_HTTPHEADER => ['Authorization: Bearer ' . getenv('FISKIT_API_KEY')],
]);
file_put_contents('factura.pdf', curl_exec($ch));`,
    csharp: `using var http = new HttpClient();
http.DefaultRequestHeaders.Authorization = new System.Net.Http.Headers.AuthenticationHeaderValue(
    "Bearer", Environment.GetEnvironmentVariable("FISKIT_API_KEY"));
await File.WriteAllBytesAsync("factura.pdf", await http.GetByteArrayAsync("${url}"));`,
    java: `var request = HttpRequest.newBuilder(URI.create("${url}"))
    .header("Authorization", "Bearer " + System.getenv("FISKIT_API_KEY"))
    .build();
HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofFile(Path.of("factura.pdf")));`,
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
  /** Invoice C with the data that only goes on the PDF. */
  invoiceCWithDetails: {
    voucher_type: "invoice_c",
    receiver: { name: "Juan Pérez", email: "juan@example.com" },
    amounts: { total: 3000 },
    items: [{ description: "Plan mensual", quantity: 2, unit_price: 1500 }],
    notes: "Pedido #1005",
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
    csharp: csharpService(url),
    java: javaService(url),
  };
}

/** JSON for a C# raw string literal or a Java text block, indented to sit inside the call. */
function jsonBlock(body: Json, spaces: number): string {
  return JSON.stringify(body, null, 2)
    .split("\n")
    .map((line) => " ".repeat(spaces) + line)
    .join("\n");
}

function csharpCreate(url: string, body: Json, idempotencyKey: string): string {
  return `using System.Net.Http.Headers;
using System.Text;

using var http = new HttpClient();
http.DefaultRequestHeaders.Authorization =
    new AuthenticationHeaderValue("Bearer", Environment.GetEnvironmentVariable("FISKIT_API_KEY"));

var request = new HttpRequestMessage(HttpMethod.Post, "${url}");
request.Headers.Add("Idempotency-Key", "${idempotencyKey}");
request.Content = new StringContent("""
${jsonBlock(body, 4)}
    """, Encoding.UTF8, "application/json");

var response = await http.SendAsync(request);
Console.WriteLine(await response.Content.ReadAsStringAsync());`;
}

function javaCreate(url: string, body: Json, idempotencyKey: string): string {
  return `import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

var request = HttpRequest.newBuilder(URI.create("${url}"))
    .header("Authorization", "Bearer " + System.getenv("FISKIT_API_KEY"))
    .header("Idempotency-Key", "${idempotencyKey}")
    .header("Content-Type", "application/json")
    .POST(HttpRequest.BodyPublishers.ofString("""
${jsonBlock(body, 8)}
        """))
    .build();

var response = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString());
System.out.println(response.body());`;
}

function csharpGet(url: string): string {
  return `using var http = new HttpClient();
http.DefaultRequestHeaders.Authorization = new System.Net.Http.Headers.AuthenticationHeaderValue(
    "Bearer", Environment.GetEnvironmentVariable("FISKIT_API_KEY"));
var invoice = await http.GetStringAsync("${url}");`;
}

function javaGet(url: string): string {
  return `var request = HttpRequest.newBuilder(URI.create("${url}"))
    .header("Authorization", "Bearer " + System.getenv("FISKIT_API_KEY"))
    .build();
var invoice = HttpClient.newHttpClient().send(request, HttpResponse.BodyHandlers.ofString()).body();`;
}

function csharpService(url: string): string {
  return `// Services/FiskitService.cs
using System.Net.Http.Headers;
using System.Net.Http.Json;
using System.Text.Json;

public class FiskitService
{
    private static readonly HttpClient Http = new();
    private const string Url = "${url}";

    /// <summary>Issues the invoice of a paid sale. Retrying with the same sale never duplicates it.</summary>
    public async Task<JsonElement> IssueInvoiceAsync(string saleId, decimal total)
    {
        var request = new HttpRequestMessage(HttpMethod.Post, Url)
        {
            Content = JsonContent.Create(new { voucher_type = "invoice_c", amounts = new { total } }),
        };
        request.Headers.Authorization =
            new AuthenticationHeaderValue("Bearer", Environment.GetEnvironmentVariable("FISKIT_API_KEY"));
        request.Headers.Add("Idempotency-Key", $"sale-{saleId}");

        var response = await Http.SendAsync(request);
        var invoice = await response.Content.ReadFromJsonAsync<JsonElement>();
        if (!response.IsSuccessStatusCode)
            throw new InvalidOperationException(invoice.GetProperty("error").GetProperty("message").GetString());
        return invoice; // status "authorized" has number and cae; "pending" is finished in the background
    }
}

// When the payment is confirmed:
//   var invoice = await fiskit.IssueInvoiceAsync(sale.Id, sale.Total);
//   sale.InvoiceId = invoice.GetProperty("id").GetString();`;
}

function javaService(url: string): string {
  return `// src/main/java/com/example/billing/FiskitService.java
package com.example.billing;

import java.io.IOException;
import java.math.BigDecimal;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;

public class FiskitService {

    private static final String URL = "${url}";
    private final HttpClient http = HttpClient.newHttpClient();

    /** Issues the invoice of a paid sale. Retrying with the same sale never duplicates it. */
    public String issueInvoice(String saleId, BigDecimal total) throws IOException, InterruptedException {
        var body = """
            {"voucher_type": "invoice_c", "amounts": {"total": %s}}
            """.formatted(total.toPlainString());
        var request = HttpRequest.newBuilder(URI.create(URL))
            .header("Authorization", "Bearer " + System.getenv("FISKIT_API_KEY"))
            .header("Idempotency-Key", "sale-" + saleId)
            .header("Content-Type", "application/json")
            .POST(HttpRequest.BodyPublishers.ofString(body))
            .build();
        var response = http.send(request, HttpResponse.BodyHandlers.ofString());
        if (response.statusCode() >= 400) {
            throw new IllegalStateException(response.body());
        }
        return response.body(); // JSON: read status, id and cae with your JSON library (for example Jackson)
    }
}

// When the payment is confirmed:
//   String invoice = fiskit.issueInvoice(sale.getId(), sale.getTotal());`;
}
