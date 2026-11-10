import { redirect } from "next/navigation";

/** Certificates now live in "Connect to ARCA"; the old address keeps working. */
export default function CredentialsPage() {
  redirect("/dashboard/connect#certificates");
}
