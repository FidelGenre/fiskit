import Link from "next/link";
import { ArrowUpRight, Check } from "lucide-react";
import type { ReactNode } from "react";
import { CopyButton } from "@/components/dashboard/copy-button";
import { CodeTabs } from "@/components/marketing/code-tabs";
import {
  serviceSamples,
  createInvoiceSamples,
  getInvoiceSamples,
  getInvoicePdfSamples,
  SAMPLE_BODIES,
  type SampleLanguage,
  type Samples,
} from "@/lib/code-samples";
import { API_DOCS_URL, CONTACT_EMAIL, PUBLIC_API_URL, SITE_URL } from "@/lib/public-api";
import { getMessages } from "@/lib/i18n/server";

const INVOICE_ID = "20e0287c-eba4-4e17-803a-e60a4561298f";

const TAXPAYER_REQUEST = `curl ${PUBLIC_API_URL}/v1/taxpayers/30712345671 \
  -H "Authorization: Bearer $FISKIT_API_KEY"`;

const TAXPAYER_RESPONSE = `{
  "object": "taxpayer",
  "cuit": 30712345671,
  "name": "ACME SA",
  "type": "company",
  "active": true,
  "vat_condition": "registered",
  "receiver_vat_condition_id": 1,
  "voucher_letter_for_registered_issuer": "A",
  "monotributo_category": null,
  "address": {
    "street": "AV CORRIENTES 1234",
    "city": "CIUDAD AUTONOMA BUENOS AIRES",
    "province": "CIUDAD AUTONOMA BUENOS AIRES",
    "postal_code": "1043"
  }
}`;

/** False until the Java library is live on Maven Central: its tab and links stay hidden. */
const JAVA_PUBLISHED = true;

/** False until @fiskit/mcp is on npm: the MCP block of the agents section stays hidden. */
const MCP_PUBLISHED = true;

const MCP_CONFIG = `claude mcp add fiskit --env FISKIT_API_KEY=sk_test_... -- npx -y @fiskit/mcp

# Claude Desktop, Cursor, Windsurf, VS Code:
{
  "mcpServers": {
    "fiskit": {
      "command": "npx",
      "args": ["-y", "@fiskit/mcp"],
      "env": { "FISKIT_API_KEY": "sk_test_..." }
    }
  }
}`;

export const SDK_SAMPLES: Partial<Samples> = {
  node: `npm install @fiskit/node

import { Fiskit } from "@fiskit/node";

const fiskit = new Fiskit(process.env.FISKIT_API_KEY);
const invoice = await fiskit.invoices.create(
  { voucher_type: "invoice_c", amounts: { total: 1500 } },
  { idempotencyKey: "order-8812" },
);
console.log(invoice.number, invoice.cae);`,
  python: `pip install fiskit

from fiskit import Fiskit

fiskit = Fiskit()  # FISKIT_API_KEY
invoice = fiskit.invoices.create(
    {"voucher_type": "invoice_c", "amounts": {"total": 1500}},
    idempotency_key="order-8812",
)
print(invoice["number"], invoice["cae"])`,
  php: `composer require fiskit/fiskit-php

use Fiskit\\Fiskit;

$fiskit = new Fiskit(getenv('FISKIT_API_KEY'));
$invoice = $fiskit->invoices->create(
    ['voucher_type' => 'invoice_c', 'amounts' => ['total' => 1500]],
    idempotencyKey: 'order-8812',
);
echo $invoice['number'], ' ', $invoice['cae'];

// Laravel: FISKIT_API_KEY in .env
// Fiskit\\Laravel\\Facades\\Fiskit::invoices()->create([...]);`,
  csharp: `dotnet add package Fiskit

using Fiskit;

var fiskit = new FiskitClient(Environment.GetEnvironmentVariable("FISKIT_API_KEY"));
var invoice = await fiskit.Invoices.CreateAsync(
    new { voucher_type = "invoice_c", amounts = new { total = 1500 } },
    idempotencyKey: "order-8812");
Console.WriteLine($"{invoice.Number} {invoice.Cae}");

// ASP.NET Core: builder.Services.AddFiskit(o => o.ApiKey = "...");`,
  ...(JAVA_PUBLISHED
    ? {
        java: `<dependency>
    <groupId>ar.com.fiskit</groupId>
    <artifactId>fiskit-spring-boot-starter</artifactId> <!-- or fiskit-java -->
    <version>0.1.0</version>
</dependency>

Invoice invoice = fiskit.invoices().create(
        Map.of("voucher_type", "invoice_c", "amounts", Map.of("total", 1500)),
        "order-8812");
System.out.println(invoice.number() + " " + invoice.cae());`,
      }
    : {}),
  go: `go get github.com/fiskitapp/fiskit-go

client, err := fiskit.New("") // FISKIT_API_KEY
invoice, err := client.Invoices.Create(ctx, map[string]any{
	"voucher_type": "invoice_c",
	"amounts":      map[string]any{"total": 1500},
}, "order-8812")
fmt.Println(*invoice.Number, invoice.CAE)`,
};

export const SDK_LANGUAGES: readonly SampleLanguage[] = ["node", "python", "php", "csharp", "java", "go"];

/** Where each library is published and where its code lives. */
const SDK_LINKS: { label: string; registry: [string, string]; repo: string }[] = [
  { label: "Node.js", registry: ["npm", "https://www.npmjs.com/package/@fiskit/node"], repo: "https://github.com/fiskitapp/fiskit-node" },
  { label: "Python", registry: ["PyPI", "https://pypi.org/project/fiskit/"], repo: "https://github.com/fiskitapp/fiskit-python" },
  { label: "PHP / Laravel", registry: ["Packagist", "https://packagist.org/packages/fiskit/fiskit-php"], repo: "https://github.com/fiskitapp/fiskit-php" },
  { label: "C# / .NET", registry: ["NuGet", "https://www.nuget.org/packages/Fiskit"], repo: "https://github.com/fiskitapp/fiskit-dotnet" },
  ...(JAVA_PUBLISHED
    ? [{ label: "Java / Spring Boot", registry: ["Maven Central", "https://central.sonatype.com/namespace/ar.com.fiskit"] as [string, string], repo: "https://github.com/fiskitapp/fiskit-java" }]
    : []),
  { label: "Go", registry: ["pkg.go.dev", "https://pkg.go.dev/github.com/fiskitapp/fiskit-go"], repo: "https://github.com/fiskitapp/fiskit-go" },
];

const AGENT_PROMPT = (siteUrl: string, apiUrl: string) => `Integrate electronic invoicing with FisKit (Argentina, ARCA ex AFIP).
Read ${siteUrl}/llms.txt first, and ${apiUrl}/v3/api-docs for the exact schema.
- Use the official library for this language if there is one (listed in llms.txt).
- API key from the FISKIT_API_KEY environment variable; sk_test_ keys for development.
- Always send an idempotency key derived from my order id, so a retry never issues two invoices.
- Handle 202 (pending, retried by FisKit) and errors by their "code" field.`;

const WEBHOOK_EVENT = `{
  "id": "evt_5b1c0f2a9d4e4c7f8a6b3e2d1c0b9a87",
  "object": "event",
  "type": "invoice.authorized",
  "created": "2026-11-10T14:03:22Z",
  "livemode": true,
  "data": {
    "object": {
      "id": "${INVOICE_ID}",
      "object": "invoice",
      "status": "authorized",
      "voucher_type": "invoice_c",
      "point_of_sale": 1,
      "number": 42,
      "cae": "76451234567890",
      "cae_due_date": "2026-11-20",
      "authority_observations": [],
      "authority_errors": []
    }
  }
}`;

const WEBHOOK_VERIFY = `import crypto from "node:crypto";

// Express: app.post("/webhooks/fiskit", express.text({ type: "*/*" }), handler)
function verify(req) {
  const id = req.header("webhook-id");
  const timestamp = req.header("webhook-timestamp");
  const secret = Buffer.from(process.env.FISKIT_WEBHOOK_SECRET.replace("whsec_", ""), "base64");
  const expected = crypto.createHmac("sha256", secret)
    .update(\`\${id}.\${timestamp}.\${req.body}\`)
    .digest("base64");
  const received = req.header("webhook-signature").split(" ").map((s) => s.replace("v1,", ""));
  const fresh = Math.abs(Date.now() / 1000 - Number(timestamp)) < 300;
  return fresh && received.some((s) => s.length === expected.length &&
    crypto.timingSafeEqual(Buffer.from(s), Buffer.from(expected)));
}`;

const AUTHORIZED = `{
  "id": "${INVOICE_ID}",
  "object": "invoice",
  "status": "authorized",
  "point_of_sale": 1,
  "voucher_type": "invoice_c",
  "number": 1,
  "cae": "86451064578686",
  "cae_due_date": "2026-11-19",
  "authority_observations": [],
  "authority_errors": []
}`;

const ERROR = `{
  "error": {
    "type": "invalid_request_error",
    "code": "parameter_invalid",
    "message": "The total (110) must be the sum of untaxed, net, exempt, other taxes and VAT (100)",
    "param": "amounts.total",
    "request_id": "req_6f1c2b9e8a7d4c3b"
  }
}`;

/** {text} in bold monospace-free emphasis, [baseUrl] replaced with the API address. */
function Rich({ text }: { text: string }) {
  return (
    <>
      {text.split(/\{([^}]+)\}|\[baseUrl\]/).map((part, i) => {
        if (part === undefined) {
          return (
            <code key={i} className="rounded bg-surface-raised px-1.5 py-0.5 font-mono text-[13px] text-foreground">
              {PUBLIC_API_URL}
            </code>
          );
        }
        return i % 2 === 0 ? (
          part
        ) : (
          <strong key={i} className="font-medium text-foreground">
            {part}
          </strong>
        );
      })}
    </>
  );
}

function Code({ title, code }: { title: string; code: string }) {
  return (
    <div className="overflow-hidden rounded-lg border border-border bg-surface">
      <div className="flex items-center justify-between border-b border-border py-1 pl-4 pr-1">
        <span className="font-mono text-xs text-subtle">{title}</span>
        <CopyButton value={code} />
      </div>
      <pre className="overflow-x-auto p-4 font-mono text-[12.5px] leading-relaxed text-muted">
        <code>{code}</code>
      </pre>
    </div>
  );
}

function Section({ id, title, children }: { id: string; title: string; children: ReactNode }) {
  return (
    <section id={id} className="scroll-mt-24 border-t border-border py-10 first:border-t-0 first:pt-0">
      <h2 className="text-xl font-semibold tracking-tight">{title}</h2>
      <div className="mt-4 flex flex-col gap-4 text-[15px] leading-relaxed text-muted">{children}</div>
    </section>
  );
}

/** `mono`: indexes of the columns that hold code values. */
function Table({ head, rows, mono = [0] }: { head: string[]; rows: readonly (readonly string[])[]; mono?: number[] }) {
  return (
    <div className="table-scroll rounded-lg border border-border">
      <table className="w-full min-w-[560px] text-left text-sm">
        <thead className="bg-surface text-xs text-subtle">
          <tr>
            {head.map((h) => (
              <th key={h} scope="col" className="px-4 py-2.5 font-medium">
                {h}
              </th>
            ))}
          </tr>
        </thead>
        <tbody className="divide-y divide-border">
          {rows.map((row) => (
            <tr key={row.join("|")}>
              {row.map((cell, i) => (
                <td
                  key={i}
                  className={
                    mono.includes(i)
                      ? "whitespace-nowrap px-4 py-2.5 align-top font-mono text-[13px] text-foreground"
                      : "px-4 py-2.5 align-top text-muted"
                  }
                  translate={mono.includes(i) ? "no" : undefined}
                >
                  {cell}
                </td>
              ))}
            </tr>
          ))}
        </tbody>
      </table>
    </div>
  );
}

function Bullets({ items, icon = false }: { items: readonly string[]; icon?: boolean }) {
  return (
    <ul className="flex flex-col gap-2.5">
      {items.map((item) => (
        <li key={item} className="flex gap-3">
          {icon ? (
            <Check className="mt-1 h-4 w-4 shrink-0 text-good" aria-hidden />
          ) : (
            <span className="mt-2.5 h-1 w-1 shrink-0 rounded-full bg-subtle" aria-hidden />
          )}
          <span className="min-w-0">
            <Rich text={item} />
          </span>
        </li>
      ))}
    </ul>
  );
}

export async function Developers() {
  const { t } = await getMessages();
  const d = t.developers;
  const s = d.sections;
  const toc = [
    ["issue", s.issue.title],
    ["sdks", s.sdks.title],
    ["agents", s.agents.title],
    ["basics", s.basics.title],
    ["auth", s.auth.title],
    ["project", s.project.title],
    ["examples", s.examples.title],
    ["types", s.types.title],
    ["statuses", s.statuses.title],
    ["pdf", s.pdf.title],
    ["taxpayers", s.taxpayers.title],
    ["webhooks", s.webhooks.title],
    ["idempotency", s.idempotency.title],
    ["amounts", s.amounts.title],
    ["receiver", s.receiver.title],
    ["errors", s.errors.title],
    ["limits", s.limits.title],
    ["checklist", s.checklist.title],
  ] as const;

  return (
    <div className="mx-auto max-w-6xl px-4 pb-24 pt-16 sm:px-6">
      <header className="max-w-2xl">
        <p className="font-mono text-xs uppercase tracking-[0.18em] text-accent">{d.label}</p>
        <h1 className="mt-3 text-balance text-4xl font-semibold tracking-tight">{d.title}</h1>
        <p className="mt-4 text-pretty text-muted">{d.description}</p>
        <div className="mt-6 flex flex-wrap gap-x-6 gap-y-2 text-sm">
          <Link href="/guide" className="font-medium text-accent hover:underline">
            {t.marketing.footer.guide} →
          </Link>
          <a href={API_DOCS_URL} target="_blank" rel="noreferrer" className="inline-flex items-center gap-1 font-medium text-accent hover:underline">
            {d.reference}
            <ArrowUpRight className="h-3.5 w-3.5" aria-hidden />
          </a>
          <a href="/llms.txt" target="_blank" rel="noreferrer" className="inline-flex items-center gap-1 font-medium text-accent hover:underline">
            {d.forAgents}
            <ArrowUpRight className="h-3.5 w-3.5" aria-hidden />
          </a>
        </div>
      </header>

      <div className="mt-14 grid gap-12 lg:grid-cols-[12rem_minmax(0,1fr)]">
        <nav aria-label={d.contents} className="hidden lg:block">
          <div className="sticky top-24">
            <p className="text-xs font-medium uppercase tracking-wider text-subtle">{d.contents}</p>
            <ul className="mt-3 flex flex-col gap-2 text-sm">
              {toc.map(([id, title]) => (
                <li key={id}>
                  <a href={`#${id}`} className="text-muted transition-colors hover:text-foreground">
                    {title}
                  </a>
                </li>
              ))}
            </ul>
          </div>
        </nav>

        <div className="min-w-0 max-w-3xl">
          <Section id="issue" title={s.issue.title}>
            <ol className="flex flex-col gap-2">
              {s.issue.steps.map((step, i) => (
                <li key={step} className="flex gap-3">
                  <span className="mt-0.5 grid h-6 w-6 shrink-0 place-items-center rounded-full border border-border bg-surface font-mono text-[11px] text-subtle">
                    {i + 1}
                  </span>
                  <span className="min-w-0">
                    <Rich text={step} />
                  </span>
                </li>
              ))}
            </ol>
            <CodeTabs samples={createInvoiceSamples(SAMPLE_BODIES.invoiceC, "order-1001")} title={s.issue.title} />
            <Code title={s.issue.response} code={AUTHORIZED} />
            <p>
              <Rich text={s.issue.text} />
            </p>
          </Section>

          <Section id="sdks" title={s.sdks.title}>
            <p>{s.sdks.text}</p>
            <CodeTabs samples={SDK_SAMPLES} languages={SDK_LANGUAGES} title={s.sdks.title} />
            <ul className="grid gap-x-6 gap-y-2 text-sm sm:grid-cols-2">
              {SDK_LINKS.map((sdk) => (
                <li key={sdk.label} className="flex flex-wrap items-baseline gap-x-2">
                  <span className="font-medium text-foreground">{sdk.label}</span>
                  <a href={sdk.registry[1]} target="_blank" rel="noreferrer" className="text-accent hover:underline">
                    {sdk.registry[0]}
                  </a>
                  <span aria-hidden className="text-subtle">·</span>
                  <a href={sdk.repo} target="_blank" rel="noreferrer" className="text-accent hover:underline">
                    GitHub
                  </a>
                </li>
              ))}
            </ul>
            {!JAVA_PUBLISHED && <p className="text-sm">{s.sdks.others}</p>}
          </Section>

          <Section id="agents" title={s.agents.title}>
            <p>
              <Rich text={s.agents.text} />
            </p>
            <ul className="flex flex-col gap-2.5">
              {[
                [`${SITE_URL}/llms.txt`, s.agents.llms],
                [`${PUBLIC_API_URL}/v3/api-docs`, s.agents.openapi],
              ].map(([href, text]) => (
                <li key={href} className="flex gap-3">
                  <span className="mt-2.5 h-1 w-1 shrink-0 rounded-full bg-subtle" aria-hidden />
                  <span className="min-w-0">
                    <a href={href} target="_blank" rel="noreferrer" className="break-all font-mono text-[13px] text-accent hover:underline">
                      {href}
                    </a>{" "}
                    · {text}
                  </span>
                </li>
              ))}
            </ul>
            <p>{s.agents.prompt}</p>
            <Code title={s.agents.promptTitle} code={AGENT_PROMPT(SITE_URL, PUBLIC_API_URL)} />
            {MCP_PUBLISHED && (
              <>
                <h3 className="mt-2 text-base font-medium text-foreground">{s.agents.mcpTitle}</h3>
                <p>
                  <Rich text={s.agents.mcpText} />
                </p>
                <Code title="MCP" code={MCP_CONFIG} />
                <p className="text-sm">
                  <a href="https://github.com/fiskitapp/fiskit-mcp" target="_blank" rel="noreferrer" className="font-medium text-accent hover:underline">
                    {s.agents.mcpMore} →
                  </a>
                </p>
              </>
            )}
          </Section>

          <Section id="basics" title={s.basics.title}>
            <Bullets items={s.basics.items} />
          </Section>

          <Section id="auth" title={s.auth.title}>
            <p>
              <Rich text={s.auth.text} />
            </p>
            <Code title="HTTP" code={"Authorization: Bearer sk_test_…"} />
            <p className="text-sm">{s.auth.live}</p>
          </Section>

          <Section id="project" title={s.project.title}>
            <p>{s.project.text}</p>
            <Bullets items={s.project.items} />
            <Code title={`${s.project.env} · .env`} code={"FISKIT_API_KEY=sk_test_…"} />
            <Code title=".gitignore" code={".env"} />
            <h3 className="mt-2 text-base font-medium text-foreground">{s.project.service}</h3>
            <CodeTabs samples={serviceSamples()} title={s.project.service} />
          </Section>

          <Section id="examples" title={s.examples.title}>
            <h3 className="text-base font-medium text-foreground">{s.examples.invoiceB}</h3>
            <CodeTabs samples={createInvoiceSamples(SAMPLE_BODIES.invoiceB, "order-1002")} title={s.examples.invoiceB} />
            <h3 className="mt-4 text-base font-medium text-foreground">{s.examples.invoiceA}</h3>
            <CodeTabs samples={createInvoiceSamples(SAMPLE_BODIES.invoiceAServices, "order-1003")} title={s.examples.invoiceA} />
            <h3 className="mt-4 text-base font-medium text-foreground">{s.examples.creditNote}</h3>
            <CodeTabs samples={createInvoiceSamples(SAMPLE_BODIES.creditNoteC, "refund-1001")} title={s.examples.creditNote} />
            <h3 className="mt-4 text-base font-medium text-foreground">{s.examples.detailed}</h3>
            <CodeTabs samples={createInvoiceSamples(SAMPLE_BODIES.invoiceBDetailed, "order-1004")} title={s.examples.detailed} />
          </Section>

          <Section id="types" title={s.types.title}>
            <Table head={[s.types.columns.type, s.types.columns.issuer, s.types.columns.receiver]} rows={s.types.rows.map(([a, b, c]) => [c, a, b])} />
            <p className="text-sm">
              <Rich text={s.types.notes} />
            </p>
          </Section>

          <Section id="statuses" title={s.statuses.title}>
            <p>{s.statuses.text}</p>
            <Table head={[s.statuses.columns.http, s.statuses.columns.status, s.statuses.columns.meaning]} rows={s.statuses.rows} mono={[0, 1]} />
            <h3 className="mt-2 text-base font-medium text-foreground">{s.statuses.poll}</h3>
            <CodeTabs samples={getInvoiceSamples(INVOICE_ID)} title={s.statuses.poll} />
          </Section>

          <Section id="pdf" title={s.pdf.title}>
            <p>{s.pdf.text}</p>
            <p>{s.pdf.extras}</p>
            <ul className="flex flex-col gap-2">
              {s.pdf.items.map((item) => (
                <li key={item} className="flex gap-2">
                  <span className="mt-2.5 h-1 w-1 shrink-0 rounded-full bg-subtle" aria-hidden />
                  <span>
                    <Rich text={item} />
                  </span>
                </li>
              ))}
            </ul>
            <h3 className="mt-2 text-base font-medium text-foreground">{s.pdf.withDetails}</h3>
            <CodeTabs samples={createInvoiceSamples(SAMPLE_BODIES.invoiceCWithDetails, "order-1005")} title={s.pdf.withDetails} />
            <h3 className="mt-2 text-base font-medium text-foreground">{s.pdf.download}</h3>
            <CodeTabs samples={getInvoicePdfSamples(INVOICE_ID)} title={s.pdf.download} />
          </Section>

          <Section id="taxpayers" title={s.taxpayers.title}>
            <p>
              <Rich text={s.taxpayers.text} />
            </p>
            <Code title={s.taxpayers.sample} code={TAXPAYER_REQUEST} />
            <Code title={s.taxpayers.response} code={TAXPAYER_RESPONSE} />
          </Section>

          <Section id="webhooks" title={s.webhooks.title}>
            <p>{s.webhooks.text}</p>
            <ul className="flex flex-col gap-2">
              {s.webhooks.events.map((item) => (
                <li key={item} className="flex gap-2">
                  <span className="mt-2.5 h-1 w-1 shrink-0 rounded-full bg-subtle" aria-hidden />
                  <span>
                    <Rich text={item} />
                  </span>
                </li>
              ))}
            </ul>
            <p>
              <Rich text={s.webhooks.delivery} />
            </p>
            <Code title="invoice.authorized" code={WEBHOOK_EVENT} />
            <h3 className="mt-2 text-base font-medium text-foreground">{s.webhooks.verify}</h3>
            <p>
              <Rich text={s.webhooks.verifyText} />
            </p>
            <Code title="Node.js" code={WEBHOOK_VERIFY} />
          </Section>

          <Section id="idempotency" title={s.idempotency.title}>
            <p>
              <Rich text={s.idempotency.text} />
            </p>
            <Bullets items={s.idempotency.items} />
          </Section>


          <Section id="amounts" title={s.amounts.title}>
            <Bullets items={s.amounts.items} />
          </Section>

          <Section id="receiver" title={s.receiver.title}>
            <p>
              <Rich text={s.receiver.defaults} />
            </p>
            <h3 className="font-mono text-sm text-foreground">{s.receiver.documentTypes}</h3>
            <Table head={[s.receiver.columns.value, s.receiver.columns.meaning]} rows={s.receiver.documentRows} />
            <h3 className="mt-2 font-mono text-sm text-foreground">{s.receiver.vatConditions}</h3>
            <Table head={[s.receiver.columns.value, s.receiver.columns.meaning]} rows={s.receiver.vatRows} />
          </Section>

          <Section id="errors" title={s.errors.title}>
            <p>
              <Rich text={s.errors.text} />
            </p>
            <Code title="400" code={ERROR} />
            <Table head={[s.errors.columns.http, s.errors.columns.code, s.errors.columns.meaning]} rows={s.errors.rows} mono={[0, 1]} />
          </Section>

          <Section id="limits" title={s.limits.title}>
            <p>
              <Rich text={s.limits.text} />
            </p>
          </Section>

          <Section id="checklist" title={s.checklist.title}>
            <Bullets items={s.checklist.items} icon />
            <p className="text-sm">
              {t.guide.help(CONTACT_EMAIL).split(CONTACT_EMAIL)[0]}
              <a href={`mailto:${CONTACT_EMAIL}`} className="font-medium text-accent hover:underline">
                {CONTACT_EMAIL}
              </a>
              {t.guide.help(CONTACT_EMAIL).split(CONTACT_EMAIL)[1]}
            </p>
          </Section>
        </div>
      </div>
    </div>
  );
}
