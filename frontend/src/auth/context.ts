import { createContext } from 'react';

export interface Me {
  email: string | null;
  displayName: string | null;
  member: boolean;
  role: 'MEMBER' | 'ADMIN' | null;
  organizer: boolean;
}

export interface AuthState {
  /** False when the build has no Supabase config, so there's no way to log in. */
  configured: boolean;
  /** True until the stored session (and what the API makes of it) has been read. */
  loading: boolean;
  isLoggedIn: boolean;
  /** UI hints only: the API checks roles itself on every request. From /auth/me, not the token. */
  isMember: boolean;
  isOrganizer: boolean;
  email: string | null;
  displayName: string | null;
  login: (email: string, password: string) => Promise<Me | null>;
  /** Returns true when Supabase wants the address confirmed before the first login. */
  signUp: (email: string, password: string) => Promise<{ needsConfirmation: boolean }>;
  loginWithGoogle: () => Promise<void>;
  logout: () => Promise<void>;
  /** Re-reads /auth/me, e.g. after joining the league. */
  refresh: () => Promise<Me | null>;
}

export const AuthContext = createContext<AuthState>({
  configured: false,
  loading: false,
  isLoggedIn: false,
  isMember: false,
  isOrganizer: false,
  email: null,
  displayName: null,
  login: async () => null,
  signUp: async () => ({ needsConfirmation: false }),
  loginWithGoogle: async () => {},
  logout: async () => {},
  refresh: async () => null,
});
