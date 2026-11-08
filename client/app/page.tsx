import type { Metadata } from "next";
import { Navbar } from "@/components/marketing/navbar";
import { Hero } from "@/components/marketing/hero";
import { ComoFunciona, Comparacion, Faq, Funciones, LlamadoFinal, Precios } from "@/components/marketing/sections";
import { Footer } from "@/components/marketing/footer";
import { NOMBRE_PRODUCTO } from "@/lib/marca";

export const metadata: Metadata = {
  title: { absolute: `${NOMBRE_PRODUCTO} · Facturación electrónica con una llamada` },
  description:
    "API REST para emitir facturas electrónicas de ARCA con JSON: firma, tickets de WSAA, numeración y reintentos resueltos.",
};

export default function Landing() {
  return (
    <>
      <Navbar />
      <main>
        <Hero />
        <Comparacion />
        <Funciones />
        <ComoFunciona />
        <Precios />
        <Faq />
        <LlamadoFinal />
      </main>
      <Footer />
    </>
  );
}
