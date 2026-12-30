import type { ReactNode } from 'react';
import { useTranslation } from 'react-i18next';
import { Button } from '@/components/ui/button';

/**
 * A button that asks the server for a file with the login of the person (never a public link). While a file is made it cannot be pressed again
 * (F-012 AC-11.7) and says so. What went wrong stands in {@link DownloadProblem}.
 */
export function DownloadButton({
  label,
  pending,
  disabled = pending,
  onClick,
}: {
  label: string;
  pending: boolean;
  disabled?: boolean;
  onClick: () => void;
}) {
  const { t } = useTranslation();
  return (
    <Button variant="outline" disabled={disabled} onClick={onClick}>
      {pending ? t('document.preparing') : label}
    </Button>
  );
}

export function DownloadProblem({ children }: { children: ReactNode }) {
  return (
    <p role="alert" className="text-destructive w-full text-sm">
      {children}
    </p>
  );
}
