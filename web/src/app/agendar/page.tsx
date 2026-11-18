'use client';

import React, { Suspense } from 'react';
import { useSearchParams } from 'next/navigation';
import { BookingWizard } from '@/features/agendamento/BookingWizard';
import { LoadingCards } from '@/components/ui/StateFeedback';

function AgendarContent() {
  const params = useSearchParams();
  const servicoParam = params.get('servicoId');
  const barbeiroParam = params.get('barbeiroId');

  const initialServicoId = servicoParam ? Number(servicoParam) : null;
  const initialBarbeiroId = barbeiroParam ? Number(barbeiroParam) : null;

  return (
    <BookingWizard
      initialServicoId={Number.isFinite(initialServicoId) ? initialServicoId : null}
      initialBarbeiroId={Number.isFinite(initialBarbeiroId) ? initialBarbeiroId : null}
    />
  );
}

export default function AgendarPage() {
  return (
    <Suspense
      fallback={
        <div className="mx-auto max-w-[1200px] px-4 py-10 sm:px-6">
          <LoadingCards count={2} />
        </div>
      }
    >
      <AgendarContent />
    </Suspense>
  );
}
