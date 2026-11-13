import type { Locale } from "@/lib/i18n/locales";

/**
 * Terms of service and privacy policy, in both languages. Kept apart from the UI messages because they
 * are long and change on their own schedule: when they change, update UPDATED and say so by email.
 */
export const LEGAL_UPDATED = "2026-11-11";

/** paragraphs go before the list and after (if any) below it. */
export type LegalSection = { heading: string; paragraphs?: string[]; items?: string[]; after?: string[] };
export type LegalDocument = { title: string; description: string; intro: string[]; sections: LegalSection[] };

const termsEs: LegalDocument = {
  title: "Términos y condiciones",
  description: "Las condiciones para usar FisKit, su API y sus integraciones.",
  intro: [
    "Estos términos regulan el uso de FisKit (el \"Servicio\"): el sitio fiskit.com.ar, el panel, la API pública y sus librerías e integraciones. FisKit es operado por su titular, con domicilio en la Provincia de Entre Ríos, República Argentina (\"FisKit\", \"nosotros\").",
    "Al crear una cuenta o usar el Servicio aceptás estos términos y la Política de privacidad. Si usás FisKit en nombre de una empresa, declarás que tenés facultades para obligarla.",
  ],
  sections: [
    {
      heading: "1. Qué es FisKit",
      paragraphs: [
        "FisKit es una herramienta técnica que conecta tu sistema con los servicios web de ARCA (ex AFIP) para emitir comprobantes electrónicos, obtener su CAE, generar el PDF y consultar el padrón. Transmitimos a ARCA los datos que vos o tu sistema nos envían, con tu certificado o con la delegación que autorices.",
        "FisKit no es un estudio contable ni brinda asesoramiento impositivo. Qué comprobante emitir, a quién, por qué importe y con qué alícuota es tu decisión y tu responsabilidad, igual que si lo hicieras desde el sitio de ARCA.",
      ],
    },
    {
      heading: "2. Tu cuenta",
      items: [
        "Tenés que dar datos verdaderos y mantenerlos actualizados, y ser mayor de 18 años o tener capacidad para contratar.",
        "Sos responsable de todo lo que se haga con tu cuenta y tus claves de API. Guardalas en un lugar seguro, nunca en el navegador, una app móvil ni un repositorio de código. Si una clave se filtra, revocala desde el panel y avisanos.",
        "Solo podés conectar CUIT propios o de quienes te hayan autorizado expresamente a facturar en su nombre.",
      ],
    },
    {
      heading: "3. Ambientes de prueba y producción",
      paragraphs: [
        "Las claves sk_test_ emiten en el ambiente de homologación de ARCA, sin validez fiscal. Las claves sk_live_ emiten comprobantes reales, con plena validez fiscal, que no se pueden borrar: solo se anulan con una nota de crédito. Antes de pasar a producción, probá tu integración en homologación.",
      ],
    },
    {
      heading: "4. Uso permitido",
      items: [
        "Usar el Servicio solo para fines lícitos y para comprobantes que correspondan a operaciones reales.",
        "No intentar acceder a datos de otras cuentas, vulnerar la seguridad, ni sobrecargar el Servicio más allá de los límites de uso publicados.",
        "No revender el Servicio como propio ni usarlo para emitir comprobantes falsos o apócrifos.",
      ],
      after: [
        "Podemos suspender una cuenta que incumpla estas reglas o que ponga en riesgo el Servicio, a otros clientes o a terceros, avisándote cuando sea posible.",
      ],
    },
    {
      heading: "5. Planes, precios y pagos",
      items: [
        "El plan Gratis incluye una cantidad mensual de comprobantes reales por CUIT; al alcanzarla, la emisión se detiene hasta el mes siguiente o hasta que cambies de plan. Los comprobantes de prueba no cuentan.",
        "Los planes pagos se cobran por mes adelantado, en pesos argentinos, a través de Mercado Pago, según los precios publicados en el sitio al momento de contratar.",
        "Si subís de plan, se cobra la diferencia proporcional a los días que faltan del período. Si bajás o cancelás, el cambio rige al terminar el período pago, sin devoluciones por el período en curso.",
        "Los comprobantes que superen la cuota del plan se cobran al cerrar el mes, al precio por comprobante extra publicado. Si ese cobro vence sin pagarse, la emisión se limita a la cuota del plan hasta regularizarlo.",
        "Podemos cambiar los precios avisándote por email con al menos 30 días de anticipación; el cambio rige desde el período siguiente.",
      ],
    },
    {
      heading: "6. Disponibilidad",
      paragraphs: [
        "Trabajamos para que el Servicio esté disponible siempre, pero no garantizamos que funcione sin interrupciones. FisKit depende de ARCA: cuando sus servicios no responden, reintentamos la emisión en segundo plano durante hasta 24 horas, sin duplicar comprobantes, pero no podemos emitir mientras ARCA no lo permita.",
        "Podemos hacer mantenimientos, mejoras o cambios en el Servicio. Si un cambio en la API pública puede romper integraciones existentes, lo avisamos con anticipación razonable.",
      ],
    },
    {
      heading: "7. Responsabilidad",
      paragraphs: [
        "El Servicio se presta \"tal como está\". En la máxima medida que permita la ley, FisKit no responde por daños indirectos, lucro cesante, pérdida de datos o sanciones derivadas de datos incorrectos enviados por vos o tu sistema, de decisiones fiscales, de interrupciones de ARCA o de terceros, ni del uso indebido de tus claves.",
        "En cualquier caso, nuestra responsabilidad total frente a vos se limita al importe que nos hayas pagado en los últimos 3 meses. Nada de esto limita los derechos que te reconoce la Ley de Defensa del Consumidor cuando sea aplicable.",
      ],
    },
    {
      heading: "8. Tus datos y los de tus clientes",
      paragraphs: [
        "Los datos que cargás y los comprobantes que emitís son tuyos. Los tratamos solo para prestar el Servicio, según la Política de privacidad. Respecto de los datos de tus clientes que incluís en los comprobantes, vos sos el responsable y FisKit actúa como encargado del tratamiento por cuenta tuya.",
        "La obligación de conservar los comprobantes ante ARCA es tuya. Te recomendamos guardar en tu sistema el número, el CAE y el PDF de cada uno.",
      ],
    },
    {
      heading: "9. Baja",
      paragraphs: [
        "Podés dejar de usar el Servicio y pedir la baja de tu cuenta cuando quieras, escribiendo a fiskitcontact@gmail.com. Al dar de baja la cuenta se revocan sus claves de API y se eliminan sus datos según la Política de privacidad. Los comprobantes ya emitidos siguen vigentes ante ARCA.",
      ],
    },
    {
      heading: "10. Cambios en estos términos",
      paragraphs: [
        "Podemos actualizar estos términos. Si el cambio es importante, te avisamos por email con al menos 15 días de anticipación. Seguir usando el Servicio después de esa fecha implica aceptar la nueva versión.",
      ],
    },
    {
      heading: "11. Ley aplicable",
      paragraphs: [
        "Estos términos se rigen por las leyes de la República Argentina. Cualquier controversia se somete a los tribunales ordinarios competentes de la Provincia de Entre Ríos, salvo que la ley de defensa del consumidor disponga otra jurisdicción.",
        "Para cualquier consulta: fiskitcontact@gmail.com.",
      ],
    },
  ],
};

const termsEn: LegalDocument = {
  title: "Terms of service",
  description: "The conditions for using FisKit, its API and its integrations.",
  intro: [
    "These terms govern the use of FisKit (the \"Service\"): the fiskit.com.ar website, the dashboard, the public API and its libraries and integrations. FisKit is operated by its owner, domiciled in the Province of Entre Ríos, Argentina (\"FisKit\", \"we\").",
    "By creating an account or using the Service you accept these terms and the Privacy policy. If you use FisKit on behalf of a company, you state that you are authorized to bind it.",
  ],
  sections: [
    {
      heading: "1. What FisKit is",
      paragraphs: [
        "FisKit is a technical tool that connects your system to the web services of ARCA (formerly AFIP), Argentina's tax agency, to issue electronic vouchers, obtain their CAE, generate the PDF and query the taxpayer registry. We send ARCA the data that you or your system send us, with your certificate or with the delegation you authorize.",
        "FisKit is not an accounting firm and does not give tax advice. Which voucher to issue, to whom, for which amount and at which rate is your decision and your responsibility, just as if you did it on ARCA's website.",
      ],
    },
    {
      heading: "2. Your account",
      items: [
        "You must give truthful data and keep it up to date, and be over 18 or otherwise able to enter into contracts.",
        "You are responsible for everything done with your account and your API keys. Keep them safe, never in a browser, a mobile app or a code repository. If a key leaks, revoke it from the dashboard and let us know.",
        "You may only connect your own CUITs or those whose owners have expressly authorized you to invoice on their behalf.",
      ],
    },
    {
      heading: "3. Test and live environments",
      paragraphs: [
        "sk_test_ keys issue in ARCA's homologation environment, with no fiscal validity. sk_live_ keys issue real vouchers, with full fiscal validity, that cannot be deleted: they can only be cancelled with a credit note. Test your integration in homologation before going live.",
      ],
    },
    {
      heading: "4. Acceptable use",
      items: [
        "Use the Service only for lawful purposes and for vouchers that match real transactions.",
        "Do not try to access other accounts' data, breach security, or load the Service beyond the published rate limits.",
        "Do not resell the Service as your own or use it to issue false vouchers.",
      ],
      after: [
        "We may suspend an account that breaks these rules or puts the Service, other customers or third parties at risk, giving notice when possible.",
      ],
    },
    {
      heading: "5. Plans, prices and payments",
      items: [
        "The Free plan includes a monthly number of real vouchers per CUIT; once reached, issuing stops until the next month or until you change plans. Test vouchers do not count.",
        "Paid plans are charged monthly in advance, in Argentine pesos, through Mercado Pago, at the prices published on the website when you subscribe.",
        "If you upgrade, the prorated difference for the remaining days of the period is charged. If you downgrade or cancel, the change applies at the end of the paid period, with no refunds for the current period.",
        "Vouchers beyond the plan's quota are charged when the month closes, at the published price per extra voucher. If that charge becomes overdue, issuing is limited to the plan's quota until it is paid.",
        "We may change prices by notifying you by email at least 30 days in advance; the change applies from the next period.",
      ],
    },
    {
      heading: "6. Availability",
      paragraphs: [
        "We work to keep the Service available at all times, but we do not guarantee it will run without interruptions. FisKit depends on ARCA: when its services do not answer, we retry the issue in the background for up to 24 hours, without duplicating vouchers, but we cannot issue while ARCA does not allow it.",
        "We may perform maintenance, improvements or changes to the Service. If a change to the public API may break existing integrations, we announce it with reasonable notice.",
      ],
    },
    {
      heading: "7. Liability",
      paragraphs: [
        "The Service is provided \"as is\". To the fullest extent permitted by law, FisKit is not liable for indirect damages, lost profits, data loss or penalties arising from incorrect data sent by you or your system, from tax decisions, from interruptions of ARCA or third parties, or from misuse of your keys.",
        "In any case, our total liability to you is limited to the amount you paid us in the last 3 months. Nothing here limits the rights granted by consumer protection law where it applies.",
      ],
    },
    {
      heading: "8. Your data and your customers' data",
      paragraphs: [
        "The data you load and the vouchers you issue are yours. We process them only to provide the Service, as described in the Privacy policy. For your customers' data included in the vouchers, you are the controller and FisKit acts as processor on your behalf.",
        "Keeping the vouchers as ARCA requires is your obligation. We recommend storing the number, the CAE and the PDF of each one in your system.",
      ],
    },
    {
      heading: "9. Closing your account",
      paragraphs: [
        "You can stop using the Service and ask us to close your account at any time by writing to fiskitcontact@gmail.com. Closing the account revokes its API keys and deletes its data as described in the Privacy policy. Vouchers already issued remain valid before ARCA.",
      ],
    },
    {
      heading: "10. Changes to these terms",
      paragraphs: [
        "We may update these terms. If the change is significant, we notify you by email at least 15 days in advance. Continuing to use the Service after that date means you accept the new version.",
      ],
    },
    {
      heading: "11. Governing law",
      paragraphs: [
        "These terms are governed by the laws of Argentina. Any dispute is submitted to the competent ordinary courts of the Province of Entre Ríos, unless consumer protection law provides otherwise. The Spanish version prevails in case of discrepancy.",
        "For any question: fiskitcontact@gmail.com.",
      ],
    },
  ],
};

const privacyEs: LegalDocument = {
  title: "Política de privacidad",
  description: "Qué datos trata FisKit, para qué, con quién los comparte y cómo ejercer tus derechos.",
  intro: [
    "Esta política explica cómo FisKit trata los datos personales al prestar el Servicio, según la Ley 25.326 de Protección de los Datos Personales y su normativa complementaria.",
  ],
  sections: [
    {
      heading: "1. Quién es responsable",
      paragraphs: [
        "FisKit, operado por su titular con domicilio en la Provincia de Entre Ríos, Argentina, es responsable de los datos de tu cuenta. Para los datos de tus clientes que incluís en los comprobantes, el responsable sos vos y FisKit actúa como encargado del tratamiento. Contacto: fiskitcontact@gmail.com.",
      ],
    },
    {
      heading: "2. Qué datos tratamos",
      items: [
        "De tu cuenta: nombre, email, nombre de la empresa y contraseña (guardada con un algoritmo de hash, nunca en texto legible).",
        "Fiscales: CUIT, datos para imprimir en los comprobantes (razón social, domicilio, condición frente al IVA) y los certificados de ARCA que cargues. Las claves privadas de los certificados se guardan cifradas.",
        "De los comprobantes: importes, conceptos y los datos del receptor que envíes (tipo y número de documento, nombre, domicilio y email).",
        "De los pagos: el estado de tus suscripciones y cobros. Los datos de tarjetas los procesa Mercado Pago; FisKit nunca los recibe.",
        "De integraciones: si conectás Mercado Pago, los tokens de acceso (guardados cifrados) y los datos de los pagos necesarios para facturarlos.",
        "Técnicos: dirección IP, fecha y hora de los pedidos a la API, identificadores de pedido y errores, para operar el Servicio, prevenir abusos y resolver problemas.",
      ],
    },
    {
      heading: "3. Para qué los usamos",
      items: [
        "Prestar el Servicio: emitir comprobantes ante ARCA, generar y enviar el PDF, consultar el padrón y facturar las ventas de las integraciones que conectes.",
        "Administrar tu cuenta, cobrar los planes y, cuando corresponda, emitirte la factura de la suscripción.",
        "Enviarte emails operativos: confirmación de cuenta, recuperación de contraseña, avisos de cuota, fallas de emisión y cambios importantes.",
        "Mantener la seguridad, prevenir fraudes y cumplir obligaciones legales.",
      ],
      after: ["No vendemos datos, no los usamos para publicidad y no los compartimos con fines comerciales."],
    },
    {
      heading: "4. Con quién los compartimos",
      paragraphs: ["Solo con los proveedores necesarios para prestar el Servicio, que los tratan por nuestra cuenta:"],
      items: [
        "ARCA (ex AFIP): recibe los datos de cada comprobante y consulta de padrón, porque es quien los autoriza.",
        "Supabase: base de datos, alojada en San Pablo, Brasil.",
        "Fly.io: servidores de la API, en San Pablo, Brasil.",
        "Vercel: aloja el sitio y el panel, y cuenta las visitas de forma anónima.",
        "Resend: envía los emails, incluidos los PDF a tus clientes.",
        "Mercado Pago: procesa los pagos de los planes y, si lo conectás, provee los datos de tus ventas.",
      ],
    },
    {
      heading: "5. Transferencias internacionales",
      paragraphs: [
        "Algunos de estos proveedores procesan datos fuera de la Argentina (Brasil y Estados Unidos). Lo hacemos con proveedores que aplican medidas de seguridad adecuadas y solo en la medida necesaria para prestar el Servicio.",
      ],
    },
    {
      heading: "6. Cuánto tiempo los guardamos",
      items: [
        "Los datos de la cuenta y los comprobantes, mientras la cuenta esté activa.",
        "Los emails enviados, con sus adjuntos, y el historial de entregas de webhooks: 30 días.",
        "Al dar de baja la cuenta, eliminamos sus datos dentro de los 30 días, salvo lo que debamos conservar por obligaciones legales o contables.",
      ],
    },
    {
      heading: "7. Seguridad",
      paragraphs: [
        "Usamos conexiones cifradas (HTTPS), cifrado de las claves privadas y tokens, separación de datos por empresa en la base de datos, contraseñas con hash y claves de API que solo se muestran una vez. Ningún sistema es infalible: si detectamos un incidente que afecte tus datos, te avisamos.",
      ],
    },
    {
      heading: "8. Cookies",
      paragraphs: [
        "Usamos solo cookies necesarias para mantener tu sesión iniciada y el almacenamiento local del navegador para recordar preferencias, como el idioma. No usamos cookies de publicidad ni de seguimiento de terceros. Para saber cuántas personas visitan el sitio y qué páginas ven usamos Vercel Web Analytics, que no usa cookies ni identifica a nadie.",
      ],
    },
    {
      heading: "9. Tus derechos",
      paragraphs: [
        "Podés pedir acceso, rectificación, actualización o supresión de tus datos escribiendo a fiskitcontact@gmail.com. Respondemos el acceso dentro de los 10 días corridos y la rectificación o supresión dentro de los 5 días hábiles, como fija la ley.",
        "El titular de los datos personales tiene la facultad de ejercer el derecho de acceso a los mismos en forma gratuita a intervalos no inferiores a seis meses, salvo que se acredite un interés legítimo al efecto conforme lo establecido en el artículo 14, inciso 3 de la Ley Nº 25.326. La AGENCIA DE ACCESO A LA INFORMACIÓN PÚBLICA, en su carácter de Órgano de Control de la Ley Nº 25.326, tiene la atribución de atender las denuncias y reclamos que interpongan quienes resulten afectados en sus derechos por incumplimiento de las normas vigentes en materia de protección de datos personales.",
        "Si sos cliente de un comercio que factura con FisKit y querés ejercer tus derechos sobre los datos de un comprobante, dirigite primero a ese comercio, que es el responsable; si no podés, escribinos y lo canalizamos.",
      ],
    },
    {
      heading: "10. Menores",
      paragraphs: ["El Servicio está dirigido a empresas y personas que facturan, y no a menores de 18 años."],
    },
    {
      heading: "11. Cambios",
      paragraphs: [
        "Podemos actualizar esta política. Si el cambio es importante, te avisamos por email antes de que entre en vigencia.",
      ],
    },
  ],
};

const privacyEn: LegalDocument = {
  title: "Privacy policy",
  description: "Which data FisKit processes, why, with whom it is shared and how to exercise your rights.",
  intro: [
    "This policy explains how FisKit processes personal data when providing the Service, under Argentina's Personal Data Protection Law 25,326 and its related regulations.",
  ],
  sections: [
    {
      heading: "1. Who is responsible",
      paragraphs: [
        "FisKit, operated by its owner domiciled in the Province of Entre Ríos, Argentina, is the controller of your account data. For your customers' data included in the vouchers, you are the controller and FisKit acts as processor. Contact: fiskitcontact@gmail.com.",
      ],
    },
    {
      heading: "2. Which data we process",
      items: [
        "Account: name, email, company name and password (stored hashed, never in readable form).",
        "Tax data: CUIT, details printed on the vouchers (legal name, address, VAT status) and the ARCA certificates you upload. Certificate private keys are stored encrypted.",
        "Vouchers: amounts, items and the receiver data you send (document type and number, name, address and email).",
        "Payments: the status of your subscriptions and charges. Card data is processed by Mercado Pago; FisKit never receives it.",
        "Integrations: if you connect Mercado Pago, the access tokens (stored encrypted) and the payment data needed to invoice them.",
        "Technical: IP address, date and time of API requests, request ids and errors, to run the Service, prevent abuse and fix problems.",
      ],
    },
    {
      heading: "3. What we use it for",
      items: [
        "Providing the Service: issuing vouchers with ARCA, generating and sending the PDF, querying the registry and invoicing the sales of the integrations you connect.",
        "Managing your account, charging the plans and, where applicable, issuing the subscription invoice to you.",
        "Sending operational emails: account confirmation, password recovery, quota alerts, failed issues and important changes.",
        "Keeping the Service secure, preventing fraud and meeting legal obligations.",
      ],
      after: ["We do not sell data, use it for advertising or share it for commercial purposes."],
    },
    {
      heading: "4. Who we share it with",
      paragraphs: ["Only with the providers needed to run the Service, which process it on our behalf:"],
      items: [
        "ARCA (formerly AFIP): receives the data of each voucher and registry query, as the authority that authorizes them.",
        "Supabase: database, hosted in São Paulo, Brazil.",
        "Fly.io: API servers, in São Paulo, Brazil.",
        "Vercel: hosts the website and dashboard, and counts visits anonymously.",
        "Resend: sends the emails, including PDFs to your customers.",
        "Mercado Pago: processes plan payments and, if you connect it, provides your sales data.",
      ],
    },
    {
      heading: "5. International transfers",
      paragraphs: [
        "Some of these providers process data outside Argentina (Brazil and the United States). We use providers that apply adequate security measures, and only to the extent needed to provide the Service.",
      ],
    },
    {
      heading: "6. How long we keep it",
      items: [
        "Account data and vouchers, while the account is active.",
        "Sent emails, with their attachments, and webhook delivery history: 30 days.",
        "When an account is closed, we delete its data within 30 days, except what we must keep for legal or accounting obligations.",
      ],
    },
    {
      heading: "7. Security",
      paragraphs: [
        "We use encrypted connections (HTTPS), encryption of private keys and tokens, per-company data isolation in the database, hashed passwords and API keys shown only once. No system is infallible: if we detect an incident affecting your data, we let you know.",
      ],
    },
    {
      heading: "8. Cookies",
      paragraphs: [
        "We only use cookies needed to keep you signed in, and the browser's local storage to remember preferences such as the language. We do not use advertising or third-party tracking cookies. To know how many people visit the site and which pages they see we use Vercel Web Analytics, which uses no cookies and identifies no one.",
      ],
    },
    {
      heading: "9. Your rights",
      paragraphs: [
        "You can request access, correction, update or deletion of your data by writing to fiskitcontact@gmail.com. We answer access requests within 10 calendar days and correction or deletion requests within 5 business days, as the law requires.",
        "Data subjects may exercise their right of access free of charge at intervals of no less than six months, unless a legitimate interest is shown (Law 25,326, article 14.3). The Agency for Access to Public Information (AAIP), as the supervisory authority of Law 25,326, handles complaints from anyone whose rights under data protection rules are affected.",
        "If you are a customer of a business that invoices with FisKit and want to exercise your rights over a voucher's data, contact that business first, as it is the controller; if you cannot, write to us and we will route it.",
      ],
    },
    {
      heading: "10. Minors",
      paragraphs: ["The Service is aimed at businesses and people who invoice, not at minors under 18."],
    },
    {
      heading: "11. Changes",
      paragraphs: [
        "We may update this policy. If the change is significant, we notify you by email before it takes effect. The Spanish version prevails in case of discrepancy.",
      ],
    },
  ],
};

export const TERMS: Record<Locale, LegalDocument> = { es: termsEs, en: termsEn };
export const PRIVACY: Record<Locale, LegalDocument> = { es: privacyEs, en: privacyEn };
