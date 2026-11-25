import React, { useEffect, useMemo, useState } from 'react';
import {
  Alert,
  Modal,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useLocalSearchParams, useRouter } from 'expo-router';
import { Check, CheckCircle2, Clock, Scissors } from 'lucide-react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import type {
  AgendamentoResponseDTO,
  BarbeiroPublicoResponseDTO,
  ServicoResponseDTO,
} from '@shared/types/api';
import { colors, layout, radius, spacing, typography } from '@shared/theme/tokens';
import {
  formatCurrencyBRL,
  formatDateTimeBR,
  formatTimeBR,
  getTodayIsoLocal,
} from '@shared/utils/formatters';
import { agendamentoApi, catalogoApi } from '@/lib/api/endpoints';
import { useAuth } from '@/features/auth/auth-context';
import { AppButton } from '@/components/ui/AppButton';
import { EmptyState, ErrorState, LoadingState } from '@/components/ui/StateFeedback';

type Step = 1 | 2 | 3 | 4;
type AuthMode = 'register' | 'login';

interface DayOption {
  iso: string;
  labelTop: string;
  labelBottom: string;
}

function buildNextDays(count = 14): DayOption[] {
  const weekNames = ['Dom', 'Seg', 'Ter', 'Qua', 'Qui', 'Sex', 'Sáb'];
  const list: DayOption[] = [];
  const base = new Date();

  for (let i = 0; i < count; i += 1) {
    const d = new Date(base);
    d.setDate(base.getDate() + i);
    const y = d.getFullYear();
    const m = String(d.getMonth() + 1).padStart(2, '0');
    const day = String(d.getDate()).padStart(2, '0');
    const iso = `${y}-${m}-${day}`;
    const labelTop = i === 0 ? 'Hoje' : i === 1 ? 'Amanhã' : weekNames[d.getDay()];
    list.push({
      iso,
      labelTop,
      labelBottom: `${day}/${m}`,
    });
  }
  return list;
}

export default function AgendarScreen() {
  const router = useRouter();
  const params = useLocalSearchParams<{ servicoId?: string; barbeiroId?: string }>();
  const queryClient = useQueryClient();
  const { user, login, registrar, logout } = useAuth();

  const [step, setStep] = useState<Step>(1);
  const [selectedServicos, setSelectedServicos] = useState<ServicoResponseDTO[]>([]);
  const [selectedBarbeiro, setSelectedBarbeiro] = useState<BarbeiroPublicoResponseDTO | null>(null);
  const [selectedDateIso, setSelectedDateIso] = useState<string>(() => getTodayIsoLocal());
  const [selectedTime, setSelectedTime] = useState<string>('');
  const [appliedParamKey, setAppliedParamKey] = useState<string>('');

  // Auth inline no passo 4
  const [authMode, setAuthMode] = useState<AuthMode>('register');
  const [nome, setNome] = useState('');
  const [telefone, setTelefone] = useState('');
  const [email, setEmail] = useState('');
  const [senha, setSenha] = useState('');
  const [ticket, setTicket] = useState<AgendamentoResponseDTO | null>(null);

  const days = useMemo(() => buildNextDays(14), []);

  const servicosQuery = useQuery({
    queryKey: ['catalogo', 'servicos'],
    queryFn: () => catalogoApi.listarServicos(true, 50),
  });

  const barbeirosQuery = useQuery({
    queryKey: ['catalogo', 'barbeiros'],
    queryFn: () => catalogoApi.listarBarbeiros(true, 50),
  });

  // Aplica parâmetros vindos da vitrine quando mudam
  useEffect(() => {
    const key = `${params.servicoId ?? ''}-${params.barbeiroId ?? ''}`;
    if (!key || key === '-' || key === appliedParamKey) return;
    if (!servicosQuery.isSuccess || !barbeirosQuery.isSuccess) return;

    let hasSrv = false;
    if (params.servicoId) {
      const s = servicosQuery.data.find((item) => item.id === Number(params.servicoId));
      if (s) {
        setSelectedServicos([s]);
        setSelectedTime('');
        hasSrv = true;
      }
    }
    if (params.barbeiroId) {
      const b = barbeirosQuery.data.find((item) => item.id === Number(params.barbeiroId));
      if (b) {
        setSelectedBarbeiro(b);
        setSelectedTime('');
        setStep(hasSrv ? 3 : 1);
      }
    } else if (hasSrv) {
      setStep(2);
    }
    setAppliedParamKey(key);
  }, [
    params.servicoId,
    params.barbeiroId,
    appliedParamKey,
    servicosQuery.isSuccess,
    servicosQuery.data,
    barbeirosQuery.isSuccess,
    barbeirosQuery.data,
  ]);

  const servicoIds = useMemo(() => selectedServicos.map((s) => s.id), [selectedServicos]);
  const totalDuracao = useMemo(
    () => selectedServicos.reduce((acc, s) => acc + (s.duracaoMinutos || 30), 0),
    [selectedServicos],
  );
  const totalPreco = useMemo(
    () => selectedServicos.reduce((acc, s) => acc + Number(s.preco || 0), 0),
    [selectedServicos],
  );

  const slotsQuery = useQuery({
    queryKey: ['disponibilidade', selectedBarbeiro?.id, servicoIds, selectedDateIso],
    queryFn: () =>
      agendamentoApi.consultarDisponibilidade(
        selectedBarbeiro!.id,
        servicoIds,
        selectedDateIso,
      ),
    enabled: Boolean(selectedBarbeiro?.id && servicoIds.length > 0 && selectedDateIso),
  });

  const confirmarMutation = useMutation({
    mutationFn: async () => {
      if (!selectedServicos.length || !selectedBarbeiro || !selectedTime) {
        throw new Error('Escolha serviço, barbeiro e horário antes de confirmar.');
      }

      let activeUser = user;
      if (!activeUser) {
        if (authMode === 'register') {
          if (!nome.trim() || !telefone.trim() || !email.trim() || senha.length < 8) {
            throw new Error('Preencha nome, WhatsApp, e-mail e senha (mín. 8 caracteres).');
          }
          activeUser = await registrar({
            nome: nome.trim(),
            email: email.trim(),
            senha,
            telefone: telefone.replace(/\D/g, ''),
          });
        } else {
          if (!email.trim() || !senha) {
            throw new Error('Informe seu e-mail e senha.');
          }
          activeUser = await login({ email: email.trim(), senha });
        }
      }

      if (activeUser.role === 'ROLE_BARBEIRO') {
        throw new Error('Contas de barbeiro não podem agendar como cliente.');
      }

      const horaIso = selectedTime.length === 5 ? `${selectedTime}:00` : selectedTime;
      return agendamentoApi.criar({
        barbeiroId: selectedBarbeiro.id,
        servicoId: servicoIds[0],
        servicoIds,
        dataHora: `${selectedDateIso}T${horaIso}`,
        ...(activeUser.role === 'ROLE_GESTOR' ? { nomeNaoUsuario: activeUser.nome } : {}),
      });
    },
    onSuccess: (created) => {
      setTicket(created);
      void queryClient.invalidateQueries({ queryKey: ['disponibilidade'] });
      void queryClient.invalidateQueries({ queryKey: ['meus-agendamentos'] });
      setSelectedTime('');
      setSelectedServicos([]);
      setStep(1);
    },
    onError: (err) => {
      Alert.alert(
        'Não foi possível agendar',
        err instanceof Error ? err.message : 'Tente novamente em instantes.',
      );
    },
  });

  function toggleServico(servico: ServicoResponseDTO) {
    setSelectedTime('');
    setSelectedServicos((prev) => {
      const exists = prev.some((s) => s.id === servico.id);
      return exists ? prev.filter((s) => s.id !== servico.id) : [...prev, servico];
    });
  }

  if (user?.role === 'ROLE_BARBEIRO') {
    return (
      <SafeAreaView style={styles.safeArea} edges={['top']}>
        <View style={{ flex: 1, justifyContent: 'center', padding: spacing.lg }}>
          <EmptyState
            title="Conta de barbeiro"
            description="Contas de barbeiro gerenciam atendimentos e bloqueios pela aba Agenda. Para agendar como cliente, troque de conta na aba Conta."
            actionLabel="Abrir Minha Agenda"
            onAction={() => router.push('/agenda')}
          />
        </View>
      </SafeAreaView>
    );
  }

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      <ScrollView contentContainerStyle={styles.container}>
        <Text style={styles.eyebrow}>Reserva Online</Text>
        <Text style={styles.pageTitle}>Agendar Horário</Text>

        {/* Stepper 1-4 */}
        <View style={styles.stepper}>
          {(
            [
              { num: 1, label: 'Serviços', enabled: true },
              { num: 2, label: 'Barbeiro', enabled: selectedServicos.length > 0 },
              {
                num: 3,
                label: 'Horário',
                enabled: selectedServicos.length > 0 && Boolean(selectedBarbeiro),
              },
              {
                num: 4,
                label: 'Confirmar',
                enabled:
                  selectedServicos.length > 0 && Boolean(selectedBarbeiro) && Boolean(selectedTime),
              },
            ] as const
          ).map((s) => {
            const active = step === s.num;
            const done = step > s.num;
            return (
              <Pressable
                key={s.num}
                disabled={!s.enabled}
                onPress={() => setStep(s.num)}
                style={[
                  styles.stepBtn,
                  active && styles.stepActive,
                  done && styles.stepDone,
                  !s.enabled && { opacity: 0.4 },
                ]}
              >
                <Text style={styles.stepNum}>{done ? '✓' : s.num}</Text>
                <Text style={styles.stepLabel} numberOfLines={1}>
                  {s.label}
                </Text>
              </Pressable>
            );
          })}
        </View>

        {/* PASSO 1: SERVIÇOS */}
        {step === 1 && (
          <View style={styles.panel}>
            <Text style={styles.panelTitle}>1. Quais serviços você deseja?</Text>
            <Text style={styles.panelSub}>
              Toque para selecionar um ou mais serviços. Nada avança antes de você tocar em Continuar.
            </Text>

            {servicosQuery.isLoading && <LoadingState message="Buscando serviços..." />}
            {servicosQuery.isError && (
              <ErrorState
                message="Erro ao carregar serviços."
                onRetry={() => servicosQuery.refetch()}
              />
            )}
            {servicosQuery.isSuccess && servicosQuery.data.length === 0 && (
              <EmptyState
                title="Sem serviços ativos"
                description="Nenhum serviço disponível no momento."
              />
            )}
            {servicosQuery.isSuccess && servicosQuery.data.length > 0 && (
              <View style={styles.gapList}>
                {servicosQuery.data.map((srv) => {
                  const selected = selectedServicos.some((item) => item.id === srv.id);
                  return (
                    <Pressable
                      key={srv.id}
                      onPress={() => toggleServico(srv)}
                      style={[styles.selectCard, selected && styles.selectCardActive]}
                      accessibilityRole="checkbox"
                      accessibilityState={{ checked: selected }}
                    >
                      <View style={{ flex: 1 }}>
                        <Text style={styles.itemTitle}>{srv.nome}</Text>
                        <Text style={styles.itemMeta}>
                          {srv.duracaoMinutos} min •{' '}
                          <Text style={{ color: colors.accent, fontWeight: '800' }}>
                            {formatCurrencyBRL(srv.preco)}
                          </Text>
                        </Text>
                      </View>
                      <View style={[styles.checkCircle, selected && styles.checkCircleActive]}>
                        {selected && <Check size={14} color={colors.accentTextOnAccent} strokeWidth={3} />}
                      </View>
                    </Pressable>
                  );
                })}
              </View>
            )}

            <AppButton
              title={
                selectedServicos.length > 0
                  ? `Continuar (${selectedServicos.length} • ${formatCurrencyBRL(totalPreco)})`
                  : 'Selecione pelo menos 1 serviço'
              }
              disabled={selectedServicos.length === 0}
              onPress={() => setStep(2)}
              style={{ marginTop: spacing.lg }}
            />
          </View>
        )}

        {/* PASSO 2: BARBEIRO */}
        {step === 2 && (
          <View style={styles.panel}>
            <Text style={styles.panelTitle}>2. Escolha o barbeiro</Text>
            <Text style={styles.panelSub}>
              Selecione o profissional de sua preferência.
            </Text>

            {barbeirosQuery.isLoading && <LoadingState message="Buscando barbeiros..." />}
            {barbeirosQuery.isError && (
              <ErrorState
                message="Erro ao carregar barbeiros."
                onRetry={() => barbeirosQuery.refetch()}
              />
            )}
            {barbeirosQuery.isSuccess && barbeirosQuery.data.length === 0 && (
              <EmptyState
                title="Sem profissionais ativos"
                description="Nenhum barbeiro disponível no momento."
              />
            )}
            {barbeirosQuery.isSuccess && barbeirosQuery.data.length > 0 && (
              <View style={styles.gapList}>
                {barbeirosQuery.data.map((b) => {
                  const selected = selectedBarbeiro?.id === b.id;
                  return (
                    <Pressable
                      key={b.id}
                      onPress={() => {
                        setSelectedBarbeiro(b);
                        setSelectedTime('');
                      }}
                      style={[styles.selectCard, selected && styles.selectCardActive]}
                      accessibilityRole="radio"
                      accessibilityState={{ selected }}
                    >
                      <View style={styles.barberLeft}>
                        <Scissors size={18} color={colors.accent} />
                        <View>
                          <Text style={styles.itemTitle}>{b.nome}</Text>
                          <Text style={[styles.itemMeta, { color: colors.successText }]}>
                            ● Atendendo
                          </Text>
                        </View>
                      </View>
                      <View style={[styles.checkCircle, selected && styles.checkCircleActive]}>
                        {selected && <Check size={14} color={colors.accentTextOnAccent} strokeWidth={3} />}
                      </View>
                    </Pressable>
                  );
                })}
              </View>
            )}

            <View style={styles.rowActions}>
              <AppButton title="Voltar" variant="ghost" onPress={() => setStep(1)} style={{ flex: 1 }} />
              <AppButton
                title="Escolher Horário"
                disabled={!selectedBarbeiro}
                onPress={() => setStep(3)}
                style={{ flex: 2 }}
              />
            </View>
          </View>
        )}

        {/* PASSO 3: DATA E HORÁRIO */}
        {step === 3 && (
          <View style={styles.panel}>
            <Text style={styles.panelTitle}>3. Dia e horário</Text>
            <Text style={styles.panelSub}>
              {selectedBarbeiro?.nome} • {totalDuracao} min ({formatCurrencyBRL(totalPreco)})
            </Text>

            <ScrollView
              horizontal
              showsHorizontalScrollIndicator={false}
              contentContainerStyle={styles.daysRow}
            >
              {days.map((day) => {
                const active = selectedDateIso === day.iso;
                return (
                  <Pressable
                    key={day.iso}
                    onPress={() => {
                      setSelectedDateIso(day.iso);
                      setSelectedTime('');
                    }}
                    style={[styles.dayChip, active && styles.dayChipActive]}
                  >
                    <Text style={[styles.dayTop, active && { color: '#FFFFFF' }]}>
                      {day.labelTop}
                    </Text>
                    <Text style={[styles.dayBottom, active && { color: '#E0F2FE' }]}>
                      {day.labelBottom}
                    </Text>
                  </Pressable>
                );
              })}
            </ScrollView>

            <View style={styles.slotsHeader}>
              <View style={{ flexDirection: 'row', alignItems: 'center', gap: 6 }}>
                <Clock size={15} color={colors.accent} />
                <Text style={styles.slotsTitle}>Horários disponíveis</Text>
              </View>
              {slotsQuery.isSuccess && (
                <Text style={styles.slotsCount}>{slotsQuery.data.length} livre(s)</Text>
              )}
            </View>

            {slotsQuery.isLoading && <LoadingState message="Consultando agenda..." />}
            {slotsQuery.isError && (
              <ErrorState
                message="Não foi possível carregar horários."
                onRetry={() => slotsQuery.refetch()}
              />
            )}
            {slotsQuery.isSuccess && slotsQuery.data.length === 0 && (
              <EmptyState
                title="Sem horários livres"
                description="Tente selecionar outro dia ou outro barbeiro."
              />
            )}
            {slotsQuery.isSuccess && slotsQuery.data.length > 0 && (
              <View style={styles.slotsGrid}>
                {slotsQuery.data.map((slot) => {
                  const hhmm = formatTimeBR(slot);
                  const active = selectedTime === hhmm;
                  return (
                    <Pressable
                      key={hhmm}
                      onPress={() => setSelectedTime(hhmm)}
                      style={[styles.slotBtn, active && styles.slotBtnActive]}
                    >
                      <Text style={[styles.slotText, active && { color: '#FFFFFF' }]}>
                        {hhmm}
                      </Text>
                    </Pressable>
                  );
                })}
              </View>
            )}

            <View style={styles.rowActions}>
              <AppButton title="Voltar" variant="ghost" onPress={() => setStep(2)} style={{ flex: 1 }} />
              <AppButton
                title="Revisar e Confirmar"
                disabled={!selectedTime}
                onPress={() => setStep(4)}
                style={{ flex: 2 }}
              />
            </View>
          </View>
        )}

        {/* PASSO 4: CONFIRMAR */}
        {step === 4 && (
          <View style={styles.panel}>
            <Text style={styles.panelTitle}>4. Confirme seu agendamento</Text>

            <View style={styles.summaryBox}>
              <Text style={styles.summaryLine}>
                Serviço(s):{' '}
                <Text style={styles.summaryStrong}>
                  {selectedServicos.map((s) => s.nome).join(' + ')}
                </Text>
              </Text>
              <Text style={styles.summaryLine}>
                Barbeiro: <Text style={styles.summaryStrong}>{selectedBarbeiro?.nome}</Text>
              </Text>
              <Text style={styles.summaryLine}>
                Quando:{' '}
                <Text style={[styles.summaryStrong, { color: colors.accent }]}>
                  {formatDateTimeBR(`${selectedDateIso}T${selectedTime}:00`)}h
                </Text>
              </Text>
              <Text style={styles.summaryLine}>
                Total estimado:{' '}
                <Text style={[styles.summaryStrong, { color: colors.accent }]}>
                  {formatCurrencyBRL(totalPreco)}
                </Text>
              </Text>
            </View>

            {user ? (
              <View style={styles.userBox}>
                <View style={{ flex: 1 }}>
                  <Text style={styles.eyebrow}>Agendando como</Text>
                  <Text style={styles.itemTitle}>{user.nome}</Text>
                  <Text style={styles.itemMeta}>{user.email}</Text>
                </View>
                <AppButton title="Trocar" variant="ghost" onPress={() => void logout()} />
              </View>
            ) : (
              <View style={{ marginTop: spacing.md }}>
                <View style={styles.authTabs}>
                  <Pressable
                    onPress={() => setAuthMode('register')}
                    style={[styles.authTab, authMode === 'register' && styles.authTabActive]}
                  >
                    <Text style={styles.authTabText}>Criar conta rápida</Text>
                  </Pressable>
                  <Pressable
                    onPress={() => setAuthMode('login')}
                    style={[styles.authTab, authMode === 'login' && styles.authTabActive]}
                  >
                    <Text style={styles.authTabText}>Já tenho conta</Text>
                  </Pressable>
                </View>

                {authMode === 'register' && (
                  <>
                    <TextInput
                      placeholder="Nome completo"
                      placeholderTextColor={colors.textSubtle}
                      value={nome}
                      onChangeText={setNome}
                      style={styles.input}
                    />
                    <TextInput
                      placeholder="WhatsApp com DDD"
                      placeholderTextColor={colors.textSubtle}
                      keyboardType="phone-pad"
                      value={telefone}
                      onChangeText={setTelefone}
                      style={styles.input}
                    />
                  </>
                )}
                <TextInput
                  placeholder="E-mail"
                  placeholderTextColor={colors.textSubtle}
                  keyboardType="email-address"
                  autoCapitalize="none"
                  value={email}
                  onChangeText={setEmail}
                  style={styles.input}
                />
                <TextInput
                  placeholder="Senha (mín. 8 caracteres)"
                  placeholderTextColor={colors.textSubtle}
                  secureTextEntry
                  value={senha}
                  onChangeText={setSenha}
                  style={styles.input}
                />
              </View>
            )}

            <View style={styles.rowActions}>
              <AppButton title="Voltar" variant="ghost" onPress={() => setStep(3)} style={{ flex: 1 }} />
              <AppButton
                title="Confirmar Agendamento"
                loading={confirmarMutation.isPending}
                onPress={() => confirmarMutation.mutate()}
                style={{ flex: 2 }}
              />
            </View>
          </View>
        )}
      </ScrollView>

      {/* Modal Ticket Confirmado */}
      <Modal visible={Boolean(ticket)} transparent animationType="slide">
        <View style={styles.modalBackdrop}>
          <View style={styles.modalCard}>
            <View style={styles.ticketIcon}>
              <CheckCircle2 size={36} color={colors.successText} />
            </View>
            <Text style={styles.modalTitle}>Horário Reservado!</Text>
            <Text style={styles.modalSub}>
              Protocolo #{ticket?.id} • Pagamento no local após o atendimento.
            </Text>
            {ticket && (
              <View style={styles.summaryBox}>
                <Text style={styles.summaryLine}>
                  Serviço: <Text style={styles.summaryStrong}>{ticket.servicoNome}</Text>
                </Text>
                <Text style={styles.summaryLine}>
                  Barbeiro: <Text style={styles.summaryStrong}>{ticket.barbeiroNome}</Text>
                </Text>
                <Text style={styles.summaryLine}>
                  Data:{' '}
                  <Text style={[styles.summaryStrong, { color: colors.accent }]}>
                    {formatDateTimeBR(ticket.dataHora)}h
                  </Text>
                </Text>
              </View>
            )}
            <View style={styles.rowActions}>
              <AppButton
                title="Fechar"
                variant="secondary"
                onPress={() => setTicket(null)}
                style={{ flex: 1 }}
              />
              <AppButton
                title="Meus Horários"
                onPress={() => {
                  setTicket(null);
                  router.push('/meus-horarios');
                }}
                style={{ flex: 1 }}
              />
            </View>
          </View>
        </View>
      </Modal>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: colors.bgBase },
  container: { padding: spacing.lg, paddingBottom: spacing['2xl'] },
  eyebrow: {
    color: colors.accent,
    fontSize: typography.sizes.xs,
    fontWeight: '800',
    textTransform: 'uppercase',
    letterSpacing: 1,
  },
  pageTitle: {
    color: colors.textMain,
    fontSize: typography.sizes['2xl'],
    fontWeight: '800',
    marginBottom: spacing.md,
  },
  stepper: {
    flexDirection: 'row',
    gap: 6,
    borderRadius: radius.md,
    borderWidth: 1,
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgSurface,
    padding: 6,
    marginBottom: spacing.lg,
  },
  stepBtn: {
    flex: 1,
    minHeight: layout.minTouchTarget,
    borderRadius: radius.xs,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 4,
    paddingVertical: 6,
  },
  stepActive: { backgroundColor: colors.primary },
  stepDone: { backgroundColor: colors.successBg },
  stepNum: { color: colors.textMain, fontSize: 12, fontWeight: '800' },
  stepLabel: { color: colors.textMain, fontSize: 11, fontWeight: '600' },
  panel: {
    borderRadius: radius.md,
    borderWidth: 1,
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgSurface,
    padding: spacing.lg,
  },
  panelTitle: {
    color: colors.textMain,
    fontSize: typography.sizes.lg,
    fontWeight: '800',
  },
  panelSub: {
    color: colors.textMuted,
    fontSize: typography.sizes.sm,
    marginTop: 4,
    marginBottom: spacing.lg,
  },
  gapList: { gap: spacing.sm },
  selectCard: {
    minHeight: 68,
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgCard,
    padding: spacing.md,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.md,
  },
  selectCardActive: {
    borderColor: colors.accent,
    backgroundColor: 'rgba(37, 99, 235, 0.16)',
  },
  barberLeft: { flexDirection: 'row', alignItems: 'center', gap: spacing.md },
  itemTitle: { color: colors.textMain, fontSize: typography.sizes.base, fontWeight: '700' },
  itemMeta: { color: colors.textMuted, fontSize: typography.sizes.xs, marginTop: 2 },
  checkCircle: {
    width: 24,
    height: 24,
    borderRadius: 12,
    borderWidth: 1,
    borderColor: colors.borderHover,
    alignItems: 'center',
    justifyContent: 'center',
  },
  checkCircleActive: {
    borderColor: colors.accent,
    backgroundColor: colors.accent,
  },
  daysRow: { gap: 8, paddingBottom: spacing.md },
  dayChip: {
    minWidth: 72,
    minHeight: 58,
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgCard,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 10,
  },
  dayChipActive: {
    borderColor: colors.accent,
    backgroundColor: colors.primary,
  },
  dayTop: { color: colors.textMuted, fontSize: 12, fontWeight: '700' },
  dayBottom: { color: colors.textMain, fontSize: 14, fontWeight: '800', marginTop: 2 },
  slotsHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginTop: spacing.sm,
    marginBottom: spacing.md,
  },
  slotsTitle: { color: colors.textMain, fontSize: typography.sizes.sm, fontWeight: '700' },
  slotsCount: { color: colors.accentTextOnDark, fontSize: typography.sizes.xs, fontWeight: '700' },
  slotsGrid: {
    flexDirection: 'row',
    flexWrap: 'wrap',
    gap: 8,
  },
  slotBtn: {
    width: '31%',
    minHeight: 48,
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: colors.borderHover,
    backgroundColor: colors.bgCard,
    alignItems: 'center',
    justifyContent: 'center',
  },
  slotBtnActive: {
    borderColor: colors.accent,
    backgroundColor: colors.primary,
  },
  slotText: { color: colors.textMain, fontSize: typography.sizes.base, fontWeight: '700' },
  rowActions: {
    flexDirection: 'row',
    gap: 10,
    marginTop: spacing.lg,
  },
  summaryBox: {
    marginTop: spacing.md,
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgCard,
    padding: spacing.md,
    gap: 6,
  },
  summaryLine: { color: colors.textMuted, fontSize: typography.sizes.sm },
  summaryStrong: { color: colors.textMain, fontWeight: '700' },
  userBox: {
    marginTop: spacing.md,
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: 'rgba(56, 189, 248, 0.35)',
    backgroundColor: colors.bgCard,
    padding: spacing.md,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
  },
  authTabs: {
    flexDirection: 'row',
    gap: 6,
    backgroundColor: colors.bgBase,
    borderRadius: radius.sm,
    padding: 4,
    marginBottom: spacing.md,
  },
  authTab: {
    flex: 1,
    minHeight: layout.minTouchTarget,
    borderRadius: radius.xs,
    alignItems: 'center',
    justifyContent: 'center',
  },
  authTabActive: { backgroundColor: colors.primary },
  authTabText: { color: colors.textMain, fontSize: typography.sizes.sm, fontWeight: '700' },
  input: {
    minHeight: 48,
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: colors.borderHover,
    backgroundColor: colors.bgCard,
    paddingHorizontal: 14,
    color: colors.textMain,
    fontSize: typography.sizes.base,
    marginBottom: spacing.sm,
  },
  modalBackdrop: {
    flex: 1,
    backgroundColor: 'rgba(0,0,0,0.75)',
    justifyContent: 'center',
    padding: spacing.lg,
  },
  modalCard: {
    borderRadius: radius.lg,
    borderWidth: 1,
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgSurface,
    padding: spacing.xl,
  },
  ticketIcon: {
    alignSelf: 'center',
    width: 60,
    height: 60,
    borderRadius: 30,
    backgroundColor: colors.successBg,
    alignItems: 'center',
    justifyContent: 'center',
    marginBottom: spacing.md,
  },
  modalTitle: {
    color: colors.textMain,
    fontSize: typography.sizes.xl,
    fontWeight: '800',
    textAlign: 'center',
  },
  modalSub: {
    color: colors.textMuted,
    fontSize: typography.sizes.sm,
    textAlign: 'center',
    marginTop: 4,
  },
});
