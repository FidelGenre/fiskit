import type { Locale } from "@/lib/i18n/locales";
import type { LegalDocument } from "@/lib/legal";

/**
 * The Security page. Every claim here must match the code: if the encryption, hosting or retention
 * change, update this text in the same commit.
 */
const securityEs: LegalDocument = {
  title: "Seguridad",
  description: "Cómo FisKit protege tu certificado de ARCA, tus datos y los de tus clientes, y cómo cortás el acceso cuando quieras.",
  intro: [
    "FisKit emite comprobantes con tu CUIT. Por eso te contamos qué guardamos, cómo lo protegemos y cómo nos sacás el acceso cuando quieras, sin depender de nosotros.",
  ],
  sections: [
    {
      heading: "Nunca te pedimos tu clave fiscal",
      paragraphs: [
        "Para emitir no necesitamos tu clave fiscal ni tu usuario de ARCA, y no te los vamos a pedir nunca. Hay dos formas de conectar FisKit, y en las dos sos vos quien da el permiso desde ARCA:",
      ],
      items: [
        "Sin certificado (la recomendada): desde el Administrador de Relaciones de ARCA le autorizás a FisKit el servicio de facturación electrónica para tu CUIT. No subís ningún archivo y no hay nada que renovar.",
        "Con tu certificado: el panel genera el pedido de certificado por vos, sin comandos. Lo subís a ARCA, le habilitás el servicio de facturación electrónica y cargás el certificado que te devuelve. La clave privada se crea en nuestros servidores, se guarda cifrada y no se muestra ni se descarga nunca.",
      ],
      after: [
        "En los dos casos, ARCA solo deja usar los servicios que vos habilitaste: con ese permiso se puede facturar, no entrar a tu cuenta de ARCA ni hacer otros trámites.",
      ],
    },
    {
      heading: "Cortás el acceso cuando quieras",
      items: [
        "Si conectaste sin certificado, eliminás la relación en el Administrador de Relaciones.",
        "Si conectaste con certificado, lo revocás en ARCA, en Administración de Certificados Digitales.",
        "Desde ese momento FisKit ya no puede emitir con tu CUIT, aunque nuestros servidores siguieran funcionando. No hace falta que nos avises.",
      ],
    },
    {
      heading: "Cómo guardamos lo sensible",
      items: [
        "Las claves privadas de los certificados y los tokens de Mercado Pago y Tiendanube se cifran con AES-256-GCM.",
        "Cada certificado y cada conexión tiene su propia clave de cifrado. Esa clave a su vez está cifrada con una llave maestra que no está en la base de datos ni en el código: la tiene solo el servidor.",
        "Cada valor cifrado queda atado a su lugar: si alguien lo copiara a otra fila u otra cuenta, no se puede descifrar.",
        "Las contraseñas se guardan con Argon2id, un hash lento y con sal. Nadie puede leerlas, ni nosotros.",
        "Las claves de API se muestran una sola vez, al crearlas. Guardamos solo su huella (SHA-256), así que si se pierde una, se revoca y se crea otra.",
      ],
    },
    {
      heading: "Tus datos, separados de los de otras empresas",
      paragraphs: [
        "La base de datos aplica seguridad a nivel de fila (Row Level Security): cada pedido solo puede ver las filas de su propia empresa. Es una segunda barrera, aparte del código: aunque hubiera un error en una consulta, la base no devuelve datos de otra cuenta.",
      ],
    },
    {
      heading: "Pruebas y producción, por separado",
      items: [
        "Las claves de prueba (sk_test_) solo emiten en el ambiente de homologación de ARCA, y las de producción (sk_live_) solo en el real. No se puede emitir una factura real con una clave de prueba.",
        "Los webhooks que te enviamos van firmados (estándar Standard Webhooks), para que tu sistema pueda verificar que vienen de FisKit.",
        "La API limita la cantidad de pedidos por empresa, y el panel los intentos de inicio de sesión, para frenar abusos.",
      ],
    },
    {
      heading: "Dónde están los datos",
      items: [
        "Base de datos (Supabase) y servidores de la API (Fly.io), en San Pablo, Brasil.",
        "Sitio y panel en Vercel; emails con Resend.",
        "Todas las conexiones van cifradas con HTTPS, incluidas las que hacemos con ARCA.",
      ],
    },
    {
      heading: "Si das de baja la cuenta",
      paragraphs: [
        "Eliminamos tus datos, certificados incluidos, dentro de los 30 días, salvo lo que la ley nos obligue a conservar. Los comprobantes ya autorizados siguen registrados en ARCA, como cualquier factura electrónica.",
      ],
    },
    {
      heading: "¿Encontraste un problema de seguridad?",
      paragraphs: [
        "Escribinos a fiskitcontact@gmail.com con los detalles. Respondemos lo antes posible y te avisamos cuando esté resuelto. Si un incidente afectara tus datos, te lo comunicamos.",
      ],
    },
  ],
};

const securityEn: LegalDocument = {
  title: "Security",
  description: "How FisKit protects your ARCA certificate, your data and your customers' data, and how to cut off access whenever you want.",
  intro: [
    "FisKit issues vouchers with your CUIT. That is why we explain what we store, how we protect it and how you can take our access away at any time, without depending on us.",
  ],
  sections: [
    {
      heading: "We never ask for your tax password",
      paragraphs: [
        "We do not need your ARCA tax password (clave fiscal) or user to issue vouchers, and we will never ask for them. There are two ways to connect FisKit, and in both you grant the permission yourself in ARCA:",
      ],
      items: [
        "Without a certificate (recommended): in ARCA's Administrador de Relaciones you authorize FisKit to use the electronic invoicing service for your CUIT. You upload no files and there is nothing to renew.",
        "With your certificate: the dashboard generates the certificate request for you, no commands needed. You upload it to ARCA, enable the electronic invoicing service for it and load the certificate ARCA returns. The private key is created on our servers, stored encrypted and is never shown or downloaded.",
      ],
      after: [
        "Either way, ARCA only allows the services you enabled: that permission can issue invoices, not sign in to your ARCA account or do anything else.",
      ],
    },
    {
      heading: "You can cut off access at any time",
      items: [
        "If you connected without a certificate, remove the relationship in the Administrador de Relaciones.",
        "If you connected with a certificate, revoke it in ARCA under Administración de Certificados Digitales.",
        "From then on FisKit can no longer issue with your CUIT, even if our servers kept running. You do not need to tell us.",
      ],
    },
    {
      heading: "How we store sensitive data",
      items: [
        "Certificate private keys and Mercado Pago and Tiendanube tokens are encrypted with AES-256-GCM.",
        "Each certificate and each connection has its own encryption key. That key is in turn encrypted with a master key that is neither in the database nor in the code: only the server has it.",
        "Each encrypted value is bound to its place: copied to another row or account, it cannot be decrypted.",
        "Passwords are stored with Argon2id, a slow salted hash. Nobody can read them, not even us.",
        "API keys are shown only once, when created. We store only their fingerprint (SHA-256), so if one is lost you revoke it and create another.",
      ],
    },
    {
      heading: "Your data, kept apart from other companies",
      paragraphs: [
        "The database enforces Row Level Security: each request can only see its own company's rows. It is a second barrier, independent of the code: even if a query had a bug, the database would not return another account's data.",
      ],
    },
    {
      heading: "Test and live, kept apart",
      items: [
        "Test keys (sk_test_) only issue in ARCA's testing environment, and live keys (sk_live_) only in the real one. A test key cannot issue a real invoice.",
        "The webhooks we send are signed (Standard Webhooks), so your system can check they come from FisKit.",
        "The API limits the number of requests per company, and the dashboard limits sign-in attempts, to stop abuse.",
      ],
    },
    {
      heading: "Where the data lives",
      items: [
        "Database (Supabase) and API servers (Fly.io) in São Paulo, Brazil.",
        "Website and dashboard on Vercel; emails through Resend.",
        "Every connection is encrypted with HTTPS, including the ones we make to ARCA.",
      ],
    },
    {
      heading: "If you close your account",
      paragraphs: [
        "We delete your data, certificates included, within 30 days, except what the law requires us to keep. Vouchers already authorized remain registered with ARCA, like any electronic invoice.",
      ],
    },
    {
      heading: "Found a security issue?",
      paragraphs: [
        "Write to fiskitcontact@gmail.com with the details. We answer as soon as possible and let you know when it is fixed. If an incident affected your data, we will tell you.",
      ],
    },
  ],
};

export const SECURITY: Record<Locale, LegalDocument> = { es: securityEs, en: securityEn };
