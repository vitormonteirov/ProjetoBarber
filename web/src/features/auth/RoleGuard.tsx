'use client';

import React, { useEffect } from 'react';
import { usePathname, useRouter } from 'next/navigation';
import type { Role } from '@shared/types/api';
import { useAuth } from '@/features/auth/auth-context';
import { ForbiddenState, LoadingCards } from '@/components/ui/StateFeedback';

export function RoleGuard({
  allowedRoles,
  children,
}: {
  allowedRoles: Role[];
  children: React.ReactNode;
}) {
  const { user, isHydrated } = useAuth();
  const router = useRouter();
  const pathname = usePathname();

  useEffect(() => {
    if (isHydrated && !user) {
      const nextParam =
        pathname && pathname.startsWith('/') && !pathname.startsWith('/login')
          ? `?next=${encodeURIComponent(pathname)}`
          : '';
      router.replace(`/login${nextParam}`);
    }
  }, [isHydrated, user, router, pathname]);

  if (!isHydrated || !user) {
    return (
      <div className="mx-auto max-w-[1200px] px-4 py-10 sm:px-6">
        <LoadingCards count={2} />
      </div>
    );
  }

  if (!allowedRoles.includes(user.role)) {
    return (
      <div className="mx-auto max-w-[1200px] px-4 py-8 sm:px-6">
        <ForbiddenState />
      </div>
    );
  }

  return <>{children}</>;
}
