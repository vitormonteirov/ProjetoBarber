import React, { useMemo, useState } from 'react';
import {
  Alert,
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useRouter } from 'expo-router';
import {
  AlertTriangle,
  Award,
  CheckCircle2,
  Clock,
  Info,
  LogIn,
  XCircle,
} from 'lucide-react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import type { AgendamentoResponseDTO, StatusAgendamento } from '@shared/types/api';
import { colors, layout, radius, spacing, typography } from '@shared/theme/tokens';
import {
  formatCurrencyBRL,
  formatDateTimeBR,
  STATUS_AGENDAMENTO_LABEL,
} from '@shared/utils/formatters';
import { agendamentoApi } from '@/lib/api/endpoints';
import { useAuth } from '@/features/auth/auth-context';
import { AppButton } from '@/components/ui/AppButton';
import { EmptyState, ErrorState, LoadingState } from '@/components/ui/StateFeedback';

function StatusChip({ status }: { status: StatusAgendamento }) {
  const isDone = status === 'CONCLUIDO';
  const isCancel = status === 'CANCELADO';
  const isNoShow = status === 'NAO_COMPARECEU';

  const bg = isDone
    ? colors.successBg
    : isCancel
      ? colors.dangerBg
      : isNoShow
        ? colors.warningBg
        : 'rgba(37, 99, 235, 0.2)';

  const textColor = isDone
    ? colors.successText
    : isCancel
      ? colors.dangerText
      : isNoShow
        ? colors.warningText
        : colors.accentTextOnDark;

  return (
    <View style={[styles.badge, { backgroundColor: bg }]}>
      {isDone && <CheckCircle2 size={13} color={textColor} />}
      {isCancel && <XCircle size={13} color={textColor} />}
      {isNoShow && <AlertTriangle size={13} color={textColor} />}
      {!isDone && !isCancel && !isNoShow && <Clock size={13} color={textColor} />}
      <Text style={[styles.badgeText, { color: textColor }]}>
        {STATUS_AGENDAMENTO_LABEL[status]}
      </Text>
    </View>
  );
}

export default function MeusHorariosScreen() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const { user } = useAuth();
  const [filter, setFilter] = useState<'ativos' | 'todos'>('ativos');

  const isCliente = user?.role === 'ROLE_CLIENTE';

  const agendamentosQuery = useQuery({
    queryKey: ['meus-agendamentos'],
    queryFn: () => agendamentoApi.meusAgendamentos(0, 30),
    enabled: Boolean(isCliente),
  });

  const fidelidadeQuery = useQuery({
    queryKey: ['minha-fidelidade'],
    queryFn: agendamentoApi.minhaFidelidade,
    enabled: Boolean(isCliente),
  });

  const cancelarMutation = useMutation({
    mutationFn: (id: number) => agendamentoApi.cancelar(id),
    onSuccess: () => {
      Alert.alert('Cancelado', 'Seu agendamento foi cancelado.');
      void queryClient.invalidateQueries({ queryKey: ['meus-agendamentos'] });
      void queryClient.invalidateQueries({ queryKey: ['disponibilidade'] });
    },
    onError: (err) => {
      Alert.alert(
        'Não foi possível cancelar',
        err instanceof Error ? err.message : 'Tente novamente.',
      );
    },
  });

  const filteredList = useMemo(() => {
    const items = agendamentosQuery.data ?? [];
    return filter === 'ativos' ? items.filter((a) => a.status === 'AGENDADO') : items;
  }, [agendamentosQuery.data, filter]);

  function confirmCancel(item: AgendamentoResponseDTO) {
    Alert.alert(
      'Cancelar Agendamento',
      `Deseja cancelar "${item.servicoNome || 'Atendimento'}" em ${formatDateTimeBR(item.dataHora)}h?\n\nCancelamentos respeitam a antecedência mínima de 1 hora.`,
      [
        { text: 'Voltar', style: 'cancel' },
        {
          text: 'Sim, Cancelar',
          style: 'destructive',
          onPress: () => cancelarMutation.mutate(item.id),
        },
      ],
    );
  }

  if (!user) {
    return (
      <SafeAreaView style={styles.safeArea} edges={['top']}>
        <View style={styles.centeredWrap}>
          <EmptyState
            title="Entre para ver seus horários"
            description="Acesse sua conta de cliente para acompanhar seus agendamentos e seu Cartão Fidelidade."
            actionLabel="Entrar ou Criar Conta"
            onAction={() => router.push('/conta')}
          />
          <AppButton
            title="Ir para Conta"
            variant="secondary"
            icon={<LogIn size={16} color={colors.textMain} />}
            onPress={() => router.push('/conta')}
            style={{ marginTop: spacing.md }}
          />
        </View>
      </SafeAreaView>
    );
  }

  if (!isCliente) {
    return (
      <SafeAreaView style={styles.safeArea} edges={['top']}>
        <View style={styles.centeredWrap}>
          <EmptyState
            title="Visão exclusiva de cliente"
            description="Sua conta atual é operacional. Use a aba Agenda para gerenciar os atendimentos do dia."
            actionLabel="Abrir Agenda"
            onAction={() => router.push('/agenda')}
          />
        </View>
      </SafeAreaView>
    );
  }

  const fid = fidelidadeQuery.data;
  const metaSelos = fid?.metaSelos || 10;
  const selosAtuais = fid?.selosNoCicloAtual ?? 0;

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      <ScrollView
        contentContainerStyle={styles.container}
        refreshControl={
          <RefreshControl
            refreshing={agendamentosQuery.isRefetching || fidelidadeQuery.isRefetching}
            onRefresh={() => {
              void agendamentosQuery.refetch();
              void fidelidadeQuery.refetch();
            }}
            tintColor={colors.accent}
          />
        }
      >
        <Text style={styles.pageTitle}>Meus Horários</Text>
        <Text style={styles.pageSub}>
          Acompanhe suas reservas e seu Cartão Fidelidade.
        </Text>

        {/* Cartão Fidelidade Digital */}
        {fid && (
          <View style={styles.loyaltyCard}>
            <View style={styles.loyaltyHeader}>
              <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
                <Award size={22} color={colors.accent} />
                <View>
                  <Text style={styles.loyaltyTitle}>Cartão Fidelidade</Text>
                  <Text style={styles.loyaltyMeta}>
                    {fid.totalAtendimentosConcluidos} concluído(s)
                    {fid.recompensasAcumuladas > 0
                      ? ` • ${fid.recompensasAcumuladas} prêmio(s)`
                      : ''}
                  </Text>
                </View>
              </View>
              <View style={styles.loyaltyPill}>
                <Text style={styles.loyaltyPillText}>
                  {fid.proximaVisitaComRecompensa
                    ? '🎁 Prêmio ativo!'
                    : `${selosAtuais}/${metaSelos}`}
                </Text>
              </View>
            </View>

            <View style={styles.stampsRow}>
              {Array.from({ length: metaSelos }).map((_, idx) => {
                const n = idx + 1;
                const filled = fid.proximaVisitaComRecompensa || n <= selosAtuais;
                return (
                  <View key={n} style={[styles.stamp, filled && styles.stampFilled]}>
                    <Text style={[styles.stampText, filled && { color: colors.accentTextOnAccent }]}>
                      {filled ? '★' : n}
                    </Text>
                  </View>
                );
              })}
            </View>

            <Text style={styles.loyaltyFooter}>
              {fid.proximaVisitaComRecompensa
                ? 'Parabéns! Sua próxima visita dá direito ao benefício fidelidade.'
                : `Faltam ${fid.faltamParaRecompensa} atendimento(s) concluído(s) para completar o cartão.`}
            </Text>
          </View>
        )}

        {/* Filtros */}
        <View style={styles.filterRow}>
          <Pressable
            onPress={() => setFilter('ativos')}
            style={[styles.filterBtn, filter === 'ativos' && styles.filterBtnActive]}
          >
            <Text style={styles.filterText}>Próximos / Ativos</Text>
          </Pressable>
          <Pressable
            onPress={() => setFilter('todos')}
            style={[styles.filterBtn, filter === 'todos' && styles.filterBtnActive]}
          >
            <Text style={styles.filterText}>Histórico Completo</Text>
          </Pressable>
        </View>

        {agendamentosQuery.isLoading && <LoadingState message="Carregando horários..." />}
        {agendamentosQuery.isError && (
          <ErrorState
            message={
              agendamentosQuery.error instanceof Error
                ? agendamentosQuery.error.message
                : 'Erro ao carregar agendamentos.'
            }
            onRetry={() => agendamentosQuery.refetch()}
          />
        )}
        {agendamentosQuery.isSuccess && filteredList.length === 0 && (
          <EmptyState
            title={filter === 'ativos' ? 'Nenhum horário ativo' : 'Nenhum agendamento encontrado'}
            description="Quando você agendar um horário, ele aparecerá aqui."
            actionLabel="Agendar Agora"
            onAction={() => router.push('/agendar')}
          />
        )}

        {agendamentosQuery.isSuccess && filteredList.length > 0 && (
          <View style={styles.list}>
            {filteredList.map((item) => (
              <View key={item.id} style={styles.card}>
                <View style={styles.cardHeader}>
                  <Text style={styles.cardTitle}>{item.servicoNome || 'Atendimento'}</Text>
                  <StatusChip status={item.status} />
                </View>

                <Text style={styles.cardMeta}>
                  Barbeiro: <Text style={styles.strong}>{item.barbeiroNome}</Text>
                </Text>
                <Text style={styles.cardMeta}>
                  {formatDateTimeBR(item.dataHora)}h
                  {item.preco !== null ? ` • ${formatCurrencyBRL(item.preco)}` : ''}
                </Text>

                {item.notaAlteracao && (
                  <View style={styles.noteBox}>
                    <Info size={14} color={colors.accent} />
                    <Text style={styles.noteText}>{item.notaAlteracao}</Text>
                  </View>
                )}

                {item.status === 'AGENDADO' && (
                  <AppButton
                    title="Cancelar Horário"
                    variant="ghost"
                    loading={cancelarMutation.isPending}
                    onPress={() => confirmCancel(item)}
                    style={{ marginTop: spacing.md, borderColor: 'rgba(239,68,68,0.4)' }}
                  />
                )}
              </View>
            ))}
          </View>
        )}
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: colors.bgBase },
  centeredWrap: { flex: 1, justifyContent: 'center', padding: spacing.lg },
  container: { padding: spacing.lg, paddingBottom: spacing['2xl'] },
  pageTitle: { color: colors.textMain, fontSize: typography.sizes['2xl'], fontWeight: '800' },
  pageSub: { color: colors.textMuted, fontSize: typography.sizes.sm, marginTop: 2, marginBottom: spacing.lg },
  loyaltyCard: {
    borderRadius: radius.md,
    borderWidth: 1,
    borderColor: 'rgba(56, 189, 248, 0.4)',
    backgroundColor: colors.bgSurface,
    padding: spacing.lg,
    marginBottom: spacing.lg,
  },
  loyaltyHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
  },
  loyaltyTitle: { color: colors.textMain, fontSize: typography.sizes.base, fontWeight: '800' },
  loyaltyMeta: { color: colors.textMuted, fontSize: typography.sizes.xs },
  loyaltyPill: {
    borderRadius: radius.full,
    backgroundColor: 'rgba(37, 99, 235, 0.25)',
    paddingHorizontal: 10,
    paddingVertical: 4,
  },
  loyaltyPillText: { color: colors.accentTextOnDark, fontSize: 12, fontWeight: '800' },
  stampsRow: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 6,
    marginTop: spacing.md,
  },
  stamp: {
    width: 30,
    height: 30,
    borderRadius: 15,
    borderWidth: 1,
    borderColor: colors.borderHover,
    backgroundColor: colors.bgCard,
    alignItems: 'center',
    justifyContent: 'center',
  },
  stampFilled: { borderColor: colors.accent, backgroundColor: colors.accent },
  stampText: { color: colors.textMuted, fontSize: 11, fontWeight: '800' },
  loyaltyFooter: { color: colors.textMuted, fontSize: typography.sizes.xs, marginTop: spacing.md },
  filterRow: { flexDirection: 'row', gap: 8, marginBottom: spacing.lg },
  filterBtn: {
    flex: 1,
    minHeight: layout.minTouchTarget,
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgSurface,
    alignItems: 'center',
    justifyContent: 'center',
  },
  filterBtnActive: { borderColor: colors.accent, backgroundColor: colors.primary },
  filterText: { color: colors.textMain, fontSize: typography.sizes.sm, fontWeight: '700' },
  list: { gap: spacing.md },
  card: {
    borderRadius: radius.md,
    borderWidth: 1,
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgSurface,
    padding: spacing.lg,
  },
  cardHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: 8,
    marginBottom: 6,
  },
  cardTitle: { color: colors.textMain, fontSize: typography.sizes.base, fontWeight: '700', flex: 1 },
  badge: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    borderRadius: radius.full,
    paddingHorizontal: 10,
    paddingVertical: 4,
  },
  badgeText: { fontSize: 11, fontWeight: '800' },
  cardMeta: { color: colors.textMuted, fontSize: typography.sizes.sm, marginTop: 2 },
  strong: { color: colors.textMain, fontWeight: '700' },
  noteBox: {
    marginTop: spacing.sm,
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    borderRadius: radius.xs,
    backgroundColor: colors.bgCard,
    padding: spacing.sm,
  },
  noteText: { color: colors.textMuted, fontSize: typography.sizes.xs, flex: 1 },
});
