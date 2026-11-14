import type { PlanCode } from "@/lib/plans";

export type Environment = "test" | "live";

export type ApiError = {
  error: { type: string; code: string; message: string; param?: string; request_id?: string };
};

export type Summary = {
  environment: Environment;
  period_start: string;
  invoices_authorized: number;
  invoices_authorized_previous: number;
  invoices_rejected: number;
  invoices_in_progress: number;
  success_rate: number | null;
  success_rate_previous: number | null;
  plan: PlanCode;
  monthly_quota: number;
};

export type BillingOverview = {
  plan: PlanCode;
  payments_available: boolean;
  prices: Partial<Record<PlanCode, number>>;
  upgrade_charges: Partial<Record<PlanCode, number>>;
  current_period_end: string | null;
  plan_at_period_end: PlanCode | null;
  payer_email: string | null;
  /** Price of each live invoice past the quota, per paid plan. */
  extra_prices: Partial<Record<PlanCode, number>>;
  /** Extra invoices of closed months not paid yet, oldest first. */
  pending_overages: PendingOverage[];
};

export type PendingOverage = {
  /** Month, as "2026-11". */
  period: string;
  extra_invoices: number;
  amount: number;
  due_at: string | null;
  overdue: boolean;
};

export type ApiKey = {
  id: string;
  name: string;
  environment: Environment;
  prefix: string;
  created_at: string;
  last_used_at: string | null;
  revoked_at: string | null;
  secret?: string | null;
};

export type Credential = {
  id: string;
  environment: Environment;
  cuit: string;
  /** Null when connected by delegation: there is no certificate of its own. */
  valid_from: string | null;
  valid_until: string | null;
  status: "active" | "replaced" | "revoked";
  created_at: string;
  /** Connected without a certificate: the company authorized the platform's CUIT in ARCA. */
  delegated: boolean;
};

/** A row of the invoice list. */
export type InvoiceRow = {
  id: string;
  created_at: string;
  /** Voucher date, YYYY-MM-DD. */
  date: string;
  point_of_sale: number;
  voucher_type: string;
  number: number | null;
  status: string;
  receiver_document_type: "cuit" | "cuil" | "dni" | "final_consumer";
  receiver_document_number: string;
  total: number;
  currency: string;
  cae: string | null;
  cae_due_date: string | null;
  error: string | null;
  receiver_name: string | null;
  receiver_email: string | null;
  /** Null if the invoice is not followed for payment. */
  collection: InvoiceCollection | null;
  /** Authorized credit notes take it to zero. */
  cancelled: boolean;
  /** What the authorized credit and debit notes on it add up to. */
  credited: number;
  debited: number;
  /** Total less credit notes plus debit notes. */
  owed: number;
};

/** What was invoiced this month and what customers still owe. */
export type MonthBilling = {
  month_start: string;
  month_amount: number;
  month_invoices: number;
  unpaid: number;
  unpaid_amount: number;
  overdue: number;
  overdue_amount: number;
  customers: number;
};

/** One voucher in full, with the notes on it and, for a note, the invoice it modifies. */
export type InvoiceDetail = {
  invoice: InvoiceRow;
  concept: "products" | "services" | "products_and_services" | null;
  service_period: { from: string; to: string; payment_due_date: string } | null;
  amounts: { total: number; net: number; vat: number; untaxed: number; exempt: number } | null;
  vat_breakdown: { rate: string; taxable_base: number; amount: number }[];
  receiver_address: string | null;
  receiver_vat_condition_id: number;
  items: { description: string; quantity: number; unit_price: number }[];
  notes: string | null;
  events: InvoiceEvent[];
  notes_on_it: InvoiceRow[];
  original: InvoiceRow | null;
};

/** An invoice the company collects later (it invoices first, the customer pays by transfer). */
export type InvoiceCollection = {
  /** YYYY-MM-DD, or null if it has no date. */
  due_date: string | null;
  auto_remind: boolean;
  paid_at: string | null;
  reminders_sent: number;
  last_reminder_at: string | null;
};

/** Someone the company invoiced before, with the details of their latest invoice. */
export type Customer = {
  document_type: "cuit" | "cuil" | "dni";
  document_number: string;
  vat_condition_id: number;
  name: string | null;
  email: string | null;
  address: string | null;
  invoices: number;
  invoiced: number;
  unpaid: number;
  unpaid_amount: number;
  last_invoice_at: string;
};

export type InvoicePage = { invoices: InvoiceRow[]; page: number; has_more: boolean };

export type InvoiceEvent = {
  id: number;
  invoice_id: string;
  occurred_at: string;
  event_type: string;
  previous_status: string | null;
  new_status: string | null;
  authority_operation: string | null;
  error_code: string | null;
  message: string | null;
  point_of_sale: number;
  voucher_type: string;
  number: number | null;
};

export type Account = {
  user_id: string;
  name: string;
  email: string;
  email_verified: boolean;
  company_id: string;
  company_name: string;
};

export type SessionResponse = {
  session_token: string;
  expires_at: string;
  account: Account;
};

export type AdminAccount = { id: string; name: string; email: string };

export type AdminSessionResponse = { session_token: string; expires_at: string; admin: AdminAccount };

export type PlatformOverview = {
  companies: number;
  active: number;
  suspended: number;
  invoices_this_month: number;
};

export type AdminCompany = {
  id: string;
  name: string;
  contact_email: string;
  status: "active" | "suspended" | "closed";
  created_at: string;
  owner_name: string | null;
  owner_email: string | null;
  email_verified: boolean;
  last_login_at: string | null;
  active_api_keys: number;
  invoices_this_month: number;
  invoices_total: number;
  plan: PlanCode;
  monthly_quota: number;
};

export type AdminContact = {
  id: number;
  email: string;
  message: string;
  created_at: string;
};

export type AdminActivity = {
  id: number;
  admin_email: string;
  action: string;
  company_id: string | null;
  company_name: string | null;
  details: string | null;
  created_at: string;
};

export type PendingRequest = {
  environment: Environment;
  cuit: string;
  alias: string;
  created_at: string;
  expires_at: string;
};

export type AuthoritySettings = {
  default_point_of_sale: Record<Environment, number | null>;
  pending_requests: PendingRequest[];
  /** CUIT to authorize in ARCA to connect without a certificate (production only); null if unavailable. */
  delegate_cuit: string | null;
  /** This company is FisKit itself: it signs for the others and cannot authorize itself. */
  platform: boolean;
};

export type CertificateRequest = { csr: string; filename: string };

export type ConnectionStep = {
  key: "certificate" | "authentication" | "invoicing";
  status: "ok" | "error" | "skipped";
  detail: string | null;
  authority_code: string | null;
};

export type PointOfSale = {
  number: number;
  emission_type: string | null;
  blocked: boolean;
  dropped_on: string | null;
  enabled: boolean;
};

export type ConnectionTest = { ok: boolean; steps: ConnectionStep[]; points_of_sale: PointOfSale[] };

/** Email notices about live invoices. copy_email null means the account email. */
export type NotificationSettings = {
  invoice_copies: boolean;
  copy_email: string | null;
  failure_alerts: boolean;
};

/** An invoice of any company in the admin live view. */
export type AdminLiveInvoice = {
  id: string;
  created_at: string;
  updated_at: string;
  company_id: string;
  company_name: string;
  environment: Environment;
  voucher_type: string;
  point_of_sale: number;
  number: number | null;
  status: string;
  total: number | string;
  origin: "api" | "mercadopago" | "subscription";
  error: string | null;
};

export type IssuerVatCondition = "monotributo" | "registered" | "exempt";

/** The company's data printed on its invoice PDFs; every field null until it is filled in. */
export type IssuerProfile = {
  legal_name: string | null;
  trade_name: string | null;
  address: string | null;
  vat_condition: IssuerVatCondition | null;
  gross_income: string | null;
  activity_start: string | null;
};

export type WebhookDelivery = {
  id: string;
  event_type: string;
  invoice_id: string | null;
  status: "pending" | "delivered" | "failed";
  attempts: number;
  last_status_code: number | null;
  last_error: string | null;
  created_at: string;
  delivered_at: string | null;
};

/** The webhook endpoint of one environment (null if none) and its latest deliveries. */
export type WebhookSettings = {
  endpoint: { url: string; secret: string; created_at: string } | null;
  deliveries: WebhookDelivery[];
};

/** The company's Mercado Pago account connected by OAuth; the fields are null while not connected. */
/** The company's Tiendanube store, connected by installing the platform's app. */
export type StoreIntegration = {
  available: boolean;
  connected: boolean;
  store_id: string | null;
  environment: Environment | null;
  voucher_type: "invoice_b" | "invoice_c" | null;
  vat_rate: string | null;
  concept: "products" | "services" | null;
  enabled: boolean;
  connected_at: string | null;
};

export type PaymentIntegration = {
  available: boolean;
  connected: boolean;
  account_id: string | null;
  environment: Environment | null;
  voucher_type: "invoice_b" | "invoice_c" | null;
  vat_rate: string | null;
  concept: "products" | "services" | null;
  enabled: boolean;
  skip_transfers: boolean;
  connected_at: string | null;
};

export type AdminRemoval = "deleted" | "closed";

export type AdminCompanyDetail = {
  company: AdminCompany;
  plan_granted_until: string | null;
  profile: { legal_name: string; vat_condition: IssuerVatCondition; address: string; activity_start: string | null } | null;
  connections: { environment: Environment; kind: "certificate" | "delegated"; status: "active" | "replaced" | "revoked"; valid_until: string | null; created_at: string }[];
  invoices: AdminLiveInvoice[];
  counts: { live_authorized: number; live_rejected: number; test_authorized: number; test_rejected: number };
  subscription: AdminSubscription | null;
  payments: AdminPayment[];
  overages: AdminOverage[];
  activity: AdminActivity[];
  removal: AdminRemoval;
};

export type AdminSubscription = {
  company_id: string;
  company_name: string;
  plan: string;
  status: "pending" | "active" | "cancelled";
  payer_email: string;
  period_end: string | null;
  plan_at_period_end: string | null;
  created_at: string;
};

export type AdminPayment = {
  id: string;
  company_id: string;
  company_name: string;
  kind: string;
  plan: string;
  amount: number | string;
  status: string;
  created_at: string;
};

export type AdminOverage = {
  company_id: string;
  company_name: string;
  period: string;
  extra_invoices: number;
  amount: number | string;
  status: string;
  due_at: string | null;
};

export type AdminBilling = {
  subscriptions: AdminSubscription[];
  payments: AdminPayment[];
  overages: AdminOverage[];
  grants: { company_id: string; company_name: string; plan: string; until: string }[];
  collected_this_month: number | string;
};

export type AdminFunnel = {
  days: number;
  signed_up: number;
  verified: number;
  connected: number;
  test_invoice: number;
  live_invoice: number;
  paying: number;
  daily: { day: string; companies: number }[];
};

export type AdminSystem = {
  emails_pending: number;
  oldest_pending: string | null;
  emails_failed: number;
  failed_emails: { recipient: string; subject: string; error: string | null; created_at: string }[];
  webhooks_failed: number;
  invoices_stuck: number;
  live_rejected: number;
  certificates: { company_name: string; environment: Environment; valid_until: string }[];
  unverified_to_delete: number;
  unverified_days: number;
};
