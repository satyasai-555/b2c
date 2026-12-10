import { useState } from "react";
import { Gift, Menu, X } from "lucide-react";
import { useNavigate } from "react-router";
import { Logo } from "./UI";
import { useCandidateSession } from "../../../hooks/useCandidateSession";
import { useKeycloak } from "../../../components/auth/KeycloakProvider";

export type Action = (title: string) => void;
export default function Header(_props: { onAction: Action; beforeLogout?: () => Promise<boolean> }) {
  const [open, setOpen] = useState(false);
  const [loginError, setLoginError] = useState<string | null>(null);
  const { user, logout } = useCandidateSession();
  const keycloakAuth = useKeycloak();
  const navigate = useNavigate();
  const authenticated = keycloakAuth.authenticated;
  const handleLogout = async () => {
    setOpen(false);
    if (_props.beforeLogout && !await _props.beforeLogout()) return;
    await logout();
    navigate("/");
  };
  const handleLogin = async () => {
    setOpen(false);
    setLoginError(null);
    try {
      await keycloakAuth.login();
    } catch (error) {
      setLoginError(error instanceof Error ? error.message : "Unable to open Keycloak login.");
    }
  };
  const links = [
    ["Features", "#features"],
    ["How It Works", "#how-it-works"],
    ["Contact Us", "#contact"],
  ] as const;
  const refer = () => {
    setOpen(false);
    navigate("/refer");
  };
  const profileUser = authenticated
    ? user || { email: "", name: "Account", initials: "A" }
    : null;
  const profileMenu = profileUser ? (
    <details className="relative">
      <summary className="flex max-w-[180px] cursor-pointer list-none items-center gap-2">
        <span
          className="min-w-0 truncate text-sm font-semibold text-[#1d1d55]"
          title={profileUser.name}
        >
          {profileUser.name}
        </span>
        <span className="grid h-9 w-9 shrink-0 place-items-center rounded-full bg-indigo-50 text-xs font-bold text-brand">
          {profileUser.initials}
        </span>
      </summary>
      <div className="absolute right-0 top-11 z-50 flex min-w-36 flex-col gap-1 rounded-lg border border-line bg-white p-1 shadow-lg">
        <button
          onClick={() => navigate("/profile")}
          className="rounded px-3 py-2 text-left text-sm font-semibold hover:bg-indigo-50"
        >
          View profile
        </button>
        <button
          onClick={handleLogout}
          className="rounded px-3 py-2 text-left text-sm font-semibold hover:bg-indigo-50"
        >
          Log out
        </button>
      </div>
    </details>
  ) : (
    <button
      onClick={handleLogin}
      className="secondary border-violet-200! text-brand!"
    >
      Login / Sign Up
    </button>
  );
  return (
    <>
      <header className="sticky top-0 z-40 border-b border-line bg-white/95 backdrop-blur-md">
        <div className="wrap flex min-h-16 items-center justify-between gap-3 py-3 sm:min-h-20 sm:gap-6">
          <Logo />
          <nav className="hidden gap-6 text-sm text-slate-600 lg:flex">
            {links.map(([label, href]) => (
              <a key={href} href={href}>
                {label}
              </a>
            ))}
          </nav>
          <div className="hidden items-center gap-3 md:flex">
            <button
              onClick={refer}
              className="flex items-center gap-2 rounded-full bg-indigo-50 px-3 py-2 text-sm font-semibold text-brand"
            >
              <Gift size={18} />
              Refer &amp; earn
            </button>
            {profileMenu}
          </div>
          <button
            className="rounded-lg p-2 lg:hidden"
            aria-label={open ? "Close navigation" : "Open navigation"}
            onClick={() => setOpen(!open)}
          >
            {open ? <X /> : <Menu />}
          </button>
        </div>
        {open && (
          <nav
            aria-label="Mobile navigation"
            className="wrap flex flex-col gap-4 border-t border-line py-4 lg:hidden"
          >
            {links.map(([label, href]) => (
              <a key={href} href={href} onClick={() => setOpen(false)}>
                {label}
              </a>
            ))}
            <button className="text-left text-brand" onClick={refer}>
              Refer &amp; earn
            </button>
            {profileUser ? (
              <details className="relative self-start">
                <summary className="cursor-pointer list-none text-sm font-semibold text-brand">
                  Account
                </summary>
                <div className="mt-2 flex min-w-36 flex-col gap-1 rounded-lg border border-line bg-white p-1 shadow-lg">
                  <button
                    onClick={() => {
                      setOpen(false);
                      navigate("/profile");
                    }}
                    className="rounded px-3 py-2 text-left text-sm font-semibold hover:bg-indigo-50"
                  >
                    View profile
                  </button>
                  <button
                    onClick={handleLogout}
                    className="rounded px-3 py-2 text-left text-sm font-semibold hover:bg-indigo-50"
                  >
                    Log out
                  </button>
                </div>
              </details>
            ) : (
              <button className="primary w-full" onClick={handleLogin}>
                Login / Sign Up
              </button>
            )}
          </nav>
        )}
      </header>
      {loginError && (
        <p role="alert" className="fixed bottom-4 right-4 z-50 rounded-lg bg-red-50 px-4 py-3 text-sm text-red-700 shadow-lg">
          {loginError}
        </p>
      )}
    </>
  );
}
