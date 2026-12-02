import { createContext } from 'react';

export interface AuthState {
  /** False when the build has no Supabase config, so there's no way to log in. */
  configured: boolean;
  email: string | null;
  /** UI hint only: the API checks the role itself on every request. */
  isOrganizer: boolean;
  /** True until the stored session has been read on page load. */
  loading: boolean;
  login: (email: string, password: string) => Promise<void>;
  logout: () => Promise<void>;
}

export const AuthContext = createContext<AuthState>({
  configured: false,
  email: null,
  isOrganizer: false,
  loading: false,
  login: async () => {},
  logout: async () => {},
});
