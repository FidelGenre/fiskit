import "server-only";
import { cache } from "react";
import { backendJson, errorMessage } from "./backend";
import { requestMessages } from "./i18n/request";
import type { Account } from "./types";

/**
 * The current session's account. cache() fetches it once per request even though the header and the
 * sidebar both use it. If the session expired, redirects to login; on other errors returns null.
 */
export const currentAccount = cache(async (): Promise<Account | null> => {
  try {
    return await backendJson<Account>("account");
  } catch (e) {
    errorMessage(e, await requestMessages());
    return null;
  }
});
