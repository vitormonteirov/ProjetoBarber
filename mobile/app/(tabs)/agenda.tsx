import React, { useMemo, useState } from 'react';
import {
  Alert,
  Linking,
  Modal,
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { useMutation, useQuery, useQueryClient } from '@tanstack/react-query';
import { useRouter } from 'expo-router';
import {
  AlertTriangle,
  CalendarClock,
  CheckCircle2,
  Lock,
  MessageCircle,
  MoreHorizontal,
  Trash2,
  X,
  XCircle,
} from 'lucide-react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import type { AgendamentoResponseDTO, FormaPagamento } from '@shared/types/api';
import { colors, layout, radius, spacing, typography } from '@shared/theme/tokens';
import {
  buildWhatsAppReminderUrl,
  FORMA_PAGAMENTO_LABEL,
  formatCurrencyBRL,
  formatDateBR,
  formatDateTimeBR,
  formatTimeBR,
  getTodayIsoLocal,
} from '@shared/utils/formatters';
import { barbeiroApi, catalogoApi } from '@/lib/api/endpoints';
import { useAuth } from '@/features/auth/auth-context';
import { AppButton } from '@/components/ui/AppButton';
import { EmptyState, ErrorState, LoadingState } from '@/components/ui/StateFeedback';

type SubTab = 'agenda' | 'bloqueios';
type ActionKind = 'opcoes' | 'concluir' | 'reagendar' | 'noshow' | 'cancelar';

const FORMAS_PAGAMENTO: FormaPagamento[] = [
  'PIX',
  'DINHEIRO',
  'CARTAO_DEBITO',
  'CARTAO_CREDITO',
];

export default function AgendaOperacionalScreen() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const { user } = useAuth();
  const isGestor = user?.role === 'ROLE_GESTOR';

  const [subTab, setSubTab] = useState<SubTab>('agenda');
  const [selectedItem, setSelectedItem] = useState<AgendamentoResponseDTO | null>(null);
  const [actionKind, setActionKind] = useState<ActionKind | null>(null);

  // Concluir
  const [valorPago, setValorPago] = useState('');
  const [formaPagamento, setFormaPagamento] = useState<FormaPagamento>('PIX');

  // Reagendar
  const [novaData, setNovaData] = useState(() => getTodayIsoLocal());
  const [novaHora, setNovaHora] = useState('09:00');
  const [notaAlteracao, setNotaAlteracao] = useState('');

  // No-show / Cancelar
  const [motivoTexto, setMotivoTexto] = useState('');

  // Bloqueio
  const [bloqBarbeiroId, setBloqBarbeiroId] = useState('');
  const [bloqData, setBloqData] = useState(() => getTodayIsoLocal());
  const [bloqIni, setBloqIni] = useState('12:00');
  const [bloqFim, setBloqFim] = useState('14:00');
  const [bloqMotivo, setBloqMotivo] = useState('');

  const agendaQuery = useQuery({
    queryKey: ['operacional', 'agenda', user?.role],
    queryFn: () =>
      isGestor
        ? barbeiroApi.listarAgendaGestor('AGENDADO', 0, 100)
        : barbeiroApi.minhaAgenda(0, 100),
    enabled: Boolean(user && (user.role === 'ROLE_BARBEIRO' || user.role === 'ROLE_GESTOR')),
  });

  const bloqueiosQuery = useQuery({
    queryKey: ['operacional', 'bloqueios'],
    queryFn: () => barbeiroApi.listarBloqueios(0, 50),
    enabled: Boolean(user && (user.role === 'ROLE_BARBEIRO' || user.role === 'ROLE_GESTOR')),
  });

  const barbeirosQuery = useQuery({
    queryKey: ['catalogo', 'barbeiros'],
    queryFn: () => catalogoApi.listarBarbeiros(true, 50),
    enabled: Boolean(isGestor),
  });

  const pendentes = useMemo(
    () => (agendaQuery.data ?? []).filter((a) => a.status === 'AGENDADO'),
    [agendaQuery.data],
  );

  function closeModal() {
    setSelectedItem(null);
    setActionKind(null);
  }

  function invalidateAll() {
    void queryClient.invalidateQueries({ queryKey: ['operacional'] });
    void queryClient.invalidateQueries({ queryKey: ['disponibilidade'] });
  }

  const concluirMutation = useMutation({
    mutationFn: () => {
      if (!selectedItem) throw new Error('Agendamento inválido.');
      const parsed = valorPago.trim() !== '' ? Number(valorPago.replace(',', '.')) : null;
      if (parsed !== null && (!Number.isFinite(parsed) || parsed < 0)) {
        throw new Error('Informe um valor pago válido (maior ou igual a zero).');
      }
      return barbeiroApi.concluirAtendimento(selectedItem.id, {
        valorPago: parsed,
        formaPagamento,
      });
    },
    onSuccess: () => {
      Alert.alert('Sucesso', 'Atendimento concluído e lançado no caixa!');
      closeModal();
      invalidateAll();
    },
    onError: (err) => {
      Alert.alert('Erro', err instanceof Error ? err.message : 'Erro ao concluir atendimento.');
    },
  });

  const reagendarMutation = useMutation({
    mutationFn: () => {
      if (!selectedItem) throw new Error('Agendamento inválido.');
      if (!novaData.trim() || !novaHora.trim() || !notaAlteracao.trim()) {
        throw new Error('Informe nova data (AAAA-MM-DD), horário (HH:mm) e justificativa.');
      }
      const hora = novaHora.trim().length === 5 ? `${novaHora.trim()}:00` : novaHora.trim();
      return barbeiroApi.alterarHorario(selectedItem.id, {
        novaDataHora: `${novaData.trim()}T${hora}`,
        notaAlteracao: notaAlteracao.trim(),
      });
    },
    onSuccess: () => {
      Alert.alert('Sucesso', 'Horário atualizado!');
      closeModal();
      invalidateAll();
    },
    onError: (err) => {
      Alert.alert('Erro', err instanceof Error ? err.message : 'Erro ao alterar horário.');
    },
  });

  const noShowMutation = useMutation({
    mutationFn: () => {
      if (!selectedItem) throw new Error('Agendamento inválido.');
      return barbeiroApi.marcarNaoCompareceu(selectedItem.id, motivoTexto.trim());
    },
    onSuccess: () => {
      Alert.alert('Registrado', 'Ausência (No-Show) registrada.');
      closeModal();
      invalidateAll();
    },
    onError: (err) => {
      Alert.alert('Erro', err instanceof Error ? err.message : 'Erro ao registrar falta.');
    },
  });

  const cancelarMutation = useMutation({
    mutationFn: () => {
      if (!selectedItem) throw new Error('Agendamento inválido.');
      if (!motivoTexto.trim()) throw new Error('Informe o motivo do cancelamento.');
      return barbeiroApi.cancelarOperacional(selectedItem.id, {
        motivo: motivoTexto.trim(),
      });
    },
    onSuccess: () => {
      Alert.alert('Cancelado', 'Agendamento cancelado com sucesso.');
      closeModal();
      invalidateAll();
    },
    onError: (err) => {
      Alert.alert('Erro', err instanceof Error ? err.message : 'Erro ao cancelar.');
    },
  });

  const criarBloqueioMutation = useMutation({
    mutationFn: () => {
      if (isGestor && !bloqBarbeiroId) {
        throw new Error('Selecione o barbeiro para o bloqueio.');
      }
      if (!bloqData.trim() || !bloqIni.trim() || !bloqFim.trim() || !bloqMotivo.trim()) {
        throw new Error('Preencha data, início, fim e motivo.');
      }
      const ini = bloqIni.trim().length === 5 ? `${bloqIni.trim()}:00` : bloqIni.trim();
      const fim = bloqFim.trim().length === 5 ? `${bloqFim.trim()}:00` : bloqFim.trim();
      return barbeiroApi.criarBloqueio({
        barbeiroId: isGestor ? Number(bloqBarbeiroId) : undefined,
        dataHoraInicio: `${bloqData.trim()}T${ini}`,
        dataHoraFim: `${bloqData.trim()}T${fim}`,
        motivo: bloqMotivo.trim(),
      });
    },
    onSuccess: () => {
      Alert.alert('Bloqueado', 'Bloqueio registrado na agenda!');
      setBloqMotivo('');
      invalidateAll();
    },
    onError: (err) => {
      Alert.alert('Erro', err instanceof Error ? err.message : 'Erro ao criar bloqueio.');
    },
  });

  const removerBloqueioMutation = useMutation({
    mutationFn: (id: number) => barbeiroApi.removerBloqueio(id),
    onSuccess: () => {
      Alert.alert('Liberado', 'Bloqueio removido da agenda.');
      invalidateAll();
    },
    onError: (err) => {
      Alert.alert('Erro', err instanceof Error ? err.message : 'Erro ao remover bloqueio.');
    },
  });

  if (!user || (user.role !== 'ROLE_BARBEIRO' && user.role !== 'ROLE_GESTOR')) {
    return (
      <SafeAreaView style={styles.safeArea} edges={['top']}>
        <View style={{ flex: 1, justifyContent: 'center', padding: spacing.lg }}>
          <EmptyState
            title="Área exclusiva da equipe"
            description="Entre com uma conta de Barbeiro ou Gestor para gerenciar atendimentos e folgas."
            actionLabel="Ir para Conta"
            onAction={() => router.push('/conta')}
          />
        </View>
      </SafeAreaView>
    );
  }

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      <ScrollView
        contentContainerStyle={styles.container}
        refreshControl={
          <RefreshControl
            refreshing={agendaQuery.isRefetching || bloqueiosQuery.isRefetching}
            onRefresh={() => {
              void agendaQuery.refetch();
              void bloqueiosQuery.refetch();
            }}
            tintColor={colors.accent}
          />
        }
      >
        <Text style={styles.eyebrow}>Operação Diária</Text>
        <Text style={styles.pageTitle}>
          {isGestor ? 'Agenda Geral' : 'Minha Agenda'}
        </Text>
        <Text style={styles.pageSub}>
          {user?.nome} • Conclua atendimentos, envie lembrete no WhatsApp ou bloqueie folgas.
        </Text>

        {/* Sub-abas */}
        <View style={styles.tabBar}>
          <Pressable
            onPress={() => setSubTab('agenda')}
            style={[styles.tabBtn, subTab === 'agenda' && styles.tabBtnActive]}
          >
            <Text style={styles.tabText}>Atendimentos ({pendentes.length})</Text>
          </Pressable>
          <Pressable
            onPress={() => setSubTab('bloqueios')}
            style={[styles.tabBtn, subTab === 'bloqueios' && styles.tabBtnActive]}
          >
            <Text style={styles.tabText}>
              Folgas ({bloqueiosQuery.data?.length ?? 0})
            </Text>
          </Pressable>
        </View>

        {subTab === 'agenda' && (
          <View>
            {agendaQuery.isLoading && <LoadingState message="Carregando atendimentos..." />}
            {agendaQuery.isError && (
              <ErrorState
                message={
                  agendaQuery.error instanceof Error
                    ? agendaQuery.error.message
                    : 'Erro ao carregar agenda.'
                }
                onRetry={() => agendaQuery.refetch()}
              />
            )}
            {agendaQuery.isSuccess && pendentes.length === 0 && (
              <EmptyState
                title="Nenhum atendimento pendente"
                description="Todos os atendimentos ativos desta fila já foram concluídos."
              />
            )}

            {agendaQuery.isSuccess && pendentes.length > 0 && (
              <View style={styles.list}>
                {pendentes.map((item) => {
                  const clienteNome = item.clienteNome || item.nomeNaoUsuario || 'Cliente';
                  const tel = item.clienteTelefone || item.telefoneNaoUsuario || '';
                  const waUrl = tel
                    ? buildWhatsAppReminderUrl({
                        telefone: tel,
                        clienteNome,
                        servicoNome: item.servicoNome || 'Atendimento',
                        barbeiroNome: item.barbeiroNome,
                        dataHora: item.dataHora,
                      })
                    : null;
                  const faltas = Number(item.clienteFaltasCount || 0);

                  return (
                    <View key={item.id} style={styles.card}>
                      <View style={styles.cardTop}>
                        <View style={styles.timeBadge}>
                          <Text style={styles.timeText}>{formatTimeBR(item.dataHora)}h</Text>
                        </View>
                        <Text style={styles.dateText}>{formatDateBR(item.dataHora)}</Text>
                        {item.isNaoUsuario && (
                          <View style={styles.balcaoTag}>
                            <Text style={styles.balcaoTagText}>Balcão</Text>
                          </View>
                        )}
                      </View>

                      <Text style={styles.clientName}>{clienteNome}</Text>
                      <Text style={styles.cardMeta}>
                        {item.servicoNome || 'Serviço'}
                        {isGestor ? ` • ${item.barbeiroNome}` : ''} •{' '}
                        {item.duracaoTotalMinutos || 30} min •{' '}
                        <Text style={{ color: colors.accent, fontWeight: '800' }}>
                          {formatCurrencyBRL(item.preco)}
                        </Text>
                      </Text>

                      {(faltas > 0 || item.clienteElegivelDescontoFidelidade) && (
                        <View style={styles.badgesRow}>
                          {faltas > 0 && (
                            <View style={[styles.infoPill, { backgroundColor: colors.warningBg }]}>
                              <AlertTriangle size={12} color={colors.warningText} />
                              <Text style={[styles.infoPillText, { color: colors.warningText }]}>
                                {faltas} falta(s)
                              </Text>
                            </View>
                          )}
                          {item.clienteElegivelDescontoFidelidade && (
                            <View style={[styles.infoPill, { backgroundColor: colors.successBg }]}>
                              <Text style={[styles.infoPillText, { color: colors.successText }]}>
                                🎁 Prêmio fidelidade
                              </Text>
                            </View>
                          )}
                        </View>
                      )}

                      <View style={styles.actionsRow}>
                        <AppButton
                          title="Concluir"
                          icon={<CheckCircle2 size={16} color="#FFFFFF" />}
                          onPress={() => {
                            setSelectedItem(item);
                            setValorPago(
                              item.preco !== null && item.preco !== undefined
                                ? Number(item.preco).toFixed(2)
                                : '',
                            );
                            setFormaPagamento('PIX');
                            setActionKind('concluir');
                          }}
                          style={{ flex: 1 }}
                        />

                        {waUrl && (
                          <Pressable
                            onPress={() => {
                              if (!waUrl.startsWith('https://wa.me/')) return;
                              void Linking.openURL(waUrl).catch(() => {
                                Alert.alert(
                                  'WhatsApp indisponível',
                                  'Não foi possível abrir o WhatsApp neste dispositivo.',
                                );
                              });
                            }}
                            style={styles.waBtn}
                            accessibilityLabel={`Enviar lembrete no WhatsApp para ${clienteNome}`}
                          >
                            <MessageCircle size={18} color={colors.successText} />
                          </Pressable>
                        )}

                        <Pressable
                          onPress={() => {
                            setSelectedItem(item);
                            setActionKind('opcoes');
                          }}
                          style={styles.moreBtn}
                          accessibilityLabel={`Mais opções para ${clienteNome}`}
                        >
                          <MoreHorizontal size={20} color={colors.textMain} />
                        </Pressable>
                      </View>
                    </View>
                  );
                })}
              </View>
            )}
          </View>
        )}

        {subTab === 'bloqueios' && (
          <View style={styles.list}>
            <View style={styles.card}>
              <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8, marginBottom: 8 }}>
                <Lock size={18} color={colors.accent} />
                <Text style={styles.cardTitle}>Bloquear Horário / Folga</Text>
              </View>

              {isGestor && (barbeirosQuery.data ?? []).length > 0 && (
                <ScrollView
                  horizontal
                  showsHorizontalScrollIndicator={false}
                  contentContainerStyle={{ gap: 6, marginBottom: spacing.sm }}
                >
                  {(barbeirosQuery.data ?? []).map((b) => {
                    const active = bloqBarbeiroId === String(b.id);
                    return (
                      <Pressable
                        key={b.id}
                        onPress={() => setBloqBarbeiroId(String(b.id))}
                        style={[styles.chipPick, active && styles.chipPickActive]}
                      >
                        <Text style={styles.chipPickText}>{b.nome}</Text>
                      </Pressable>
                    );
                  })}
                </ScrollView>
              )}

              <Text style={styles.inputLabel}>Data (AAAA-MM-DD)</Text>
              <TextInput
                value={bloqData}
                onChangeText={setBloqData}
                placeholder="2026-11-18"
                placeholderTextColor={colors.textSubtle}
                style={styles.input}
              />

              <View style={{ flexDirection: 'row', gap: 10 }}>
                <View style={{ flex: 1 }}>
                  <Text style={styles.inputLabel}>Início (HH:mm)</Text>
                  <TextInput
                    value={bloqIni}
                    onChangeText={setBloqIni}
                    placeholder="12:00"
                    placeholderTextColor={colors.textSubtle}
                    style={styles.input}
                  />
                </View>
                <View style={{ flex: 1 }}>
                  <Text style={styles.inputLabel}>Fim (HH:mm)</Text>
                  <TextInput
                    value={bloqFim}
                    onChangeText={setBloqFim}
                    placeholder="14:00"
                    placeholderTextColor={colors.textSubtle}
                    style={styles.input}
                  />
                </View>
              </View>

              <Text style={styles.inputLabel}>Motivo</Text>
              <TextInput
                value={bloqMotivo}
                onChangeText={setBloqMotivo}
                placeholder="Ex: Consulta / Folga"
                placeholderTextColor={colors.textSubtle}
                style={styles.input}
              />

              <AppButton
                title="Registrar Bloqueio"
                loading={criarBloqueioMutation.isPending}
                onPress={() => criarBloqueioMutation.mutate()}
              />
            </View>

            {bloqueiosQuery.isLoading && <LoadingState message="Carregando bloqueios..." />}
            {bloqueiosQuery.isSuccess && bloqueiosQuery.data.length === 0 && (
              <EmptyState
                title="Sem bloqueios ativos"
                description="A agenda está seguindo o expediente padrão."
              />
            )}
            {bloqueiosQuery.isSuccess &&
              bloqueiosQuery.data.map((b) => (
                <View key={b.id} style={styles.card}>
                  <Text style={styles.clientName}>{b.barbeiroNome}</Text>
                  <Text style={styles.cardMeta}>{b.motivo}</Text>
                  <Text style={[styles.cardMeta, { color: colors.accentTextOnDark, marginTop: 4 }]}>
                    {formatDateTimeBR(b.dataHoraInicio)}h até {formatDateTimeBR(b.dataHoraFim)}h
                  </Text>
                  <AppButton
                    title="Remover Bloqueio"
                    variant="ghost"
                    icon={<Trash2 size={16} color={colors.dangerText} />}
                    loading={removerBloqueioMutation.isPending}
                    onPress={() =>
                      Alert.alert(
                        'Remover Bloqueio',
                        'Liberar estes horários na agenda?',
                        [
                          { text: 'Voltar', style: 'cancel' },
                          {
                            text: 'Remover',
                            style: 'destructive',
                            onPress: () => removerBloqueioMutation.mutate(b.id),
                          },
                        ],
                      )
                    }
                    style={{ marginTop: spacing.md, borderColor: 'rgba(239,68,68,0.4)' }}
                  />
                </View>
              ))}
          </View>
        )}
      </ScrollView>

      {/* Modal Opções Seguras */}
      <Modal visible={Boolean(selectedItem && actionKind === 'opcoes')} transparent animationType="fade">
        <View style={styles.modalBackdrop}>
          <View style={styles.modalCard}>
            <View style={styles.modalHeader}>
              <Text style={styles.modalTitle}>Opções do Agendamento</Text>
              <Pressable onPress={closeModal} style={styles.closeIconBtn} accessibilityLabel="Fechar">
                <X size={20} color={colors.textMain} />
              </Pressable>
            </View>
            <Text style={styles.modalSub}>
              #{selectedItem?.id} • {selectedItem?.clienteNome || selectedItem?.nomeNaoUsuario}
            </Text>

            <View style={{ gap: 10, marginTop: spacing.md }}>
              <AppButton
                title="Alterar Horário / Reagendar"
                variant="secondary"
                icon={<CalendarClock size={18} color={colors.accent} />}
                onPress={() => {
                  if (!selectedItem) return;
                  const [d, t] = selectedItem.dataHora.split('T');
                  setNovaData(d ?? getTodayIsoLocal());
                  setNovaHora((t ?? '09:00').slice(0, 5));
                  setNotaAlteracao('');
                  setActionKind('reagendar');
                }}
              />
              <AppButton
                title="Registrar Falta (No-Show)"
                variant="secondary"
                icon={<AlertTriangle size={18} color={colors.warningText} />}
                onPress={() => {
                  setMotivoTexto('Cliente não compareceu no horário');
                  setActionKind('noshow');
                }}
              />
              <AppButton
                title="Cancelar Agendamento"
                variant="danger"
                icon={<XCircle size={18} color="#FFFFFF" />}
                onPress={() => {
                  setMotivoTexto('Solicitado pelo cliente / imprevisto');
                  setActionKind('cancelar');
                }}
              />
            </View>
          </View>
        </View>
      </Modal>

      {/* Modal Concluir */}
      <Modal visible={Boolean(selectedItem && actionKind === 'concluir')} transparent animationType="slide">
        <View style={styles.modalBackdrop}>
          <View style={styles.modalCard}>
            <View style={styles.modalHeader}>
              <Text style={styles.modalTitle}>Concluir Atendimento</Text>
              <Pressable onPress={closeModal} style={styles.closeIconBtn} accessibilityLabel="Fechar">
                <X size={20} color={colors.textMain} />
              </Pressable>
            </View>
            <Text style={styles.modalSub}>
              {selectedItem?.servicoNome} •{' '}
              {selectedItem?.clienteNome || selectedItem?.nomeNaoUsuario}
            </Text>

            <Text style={[styles.inputLabel, { marginTop: spacing.md }]}>Valor Pago (R$)</Text>
            <TextInput
              keyboardType="decimal-pad"
              value={valorPago}
              onChangeText={setValorPago}
              style={[styles.input, { fontSize: 18, fontWeight: '800' }]}
            />

            <Text style={styles.inputLabel}>Forma de Pagamento</Text>
            <View style={styles.payGrid}>
              {FORMAS_PAGAMENTO.map((fp) => {
                const active = formaPagamento === fp;
                return (
                  <Pressable
                    key={fp}
                    onPress={() => setFormaPagamento(fp)}
                    style={[styles.payBtn, active && styles.payBtnActive]}
                  >
                    <Text style={styles.payText}>{FORMA_PAGAMENTO_LABEL[fp]}</Text>
                  </Pressable>
                );
              })}
            </View>

            <View style={{ flexDirection: 'row', gap: 10, marginTop: spacing.lg }}>
              <AppButton title="Voltar" variant="ghost" onPress={closeModal} style={{ flex: 1 }} />
              <AppButton
                title="Confirmar Baixa"
                loading={concluirMutation.isPending}
                onPress={() => concluirMutation.mutate()}
                style={{ flex: 2 }}
              />
            </View>
          </View>
        </View>
      </Modal>

      {/* Modal Reagendar */}
      <Modal visible={Boolean(selectedItem && actionKind === 'reagendar')} transparent animationType="slide">
        <View style={styles.modalBackdrop}>
          <View style={styles.modalCard}>
            <View style={styles.modalHeader}>
              <Text style={styles.modalTitle}>Alterar Horário</Text>
              <Pressable onPress={closeModal} style={styles.closeIconBtn} accessibilityLabel="Fechar">
                <X size={20} color={colors.textMain} />
              </Pressable>
            </View>

            <View style={{ flexDirection: 'row', gap: 10, marginTop: spacing.md }}>
              <View style={{ flex: 1 }}>
                <Text style={styles.inputLabel}>Data (AAAA-MM-DD)</Text>
                <TextInput value={novaData} onChangeText={setNovaData} style={styles.input} />
              </View>
              <View style={{ flex: 1 }}>
                <Text style={styles.inputLabel}>Hora (HH:mm)</Text>
                <TextInput value={novaHora} onChangeText={setNovaHora} style={styles.input} />
              </View>
            </View>

            <Text style={styles.inputLabel}>Justificativa *</Text>
            <TextInput
              value={notaAlteracao}
              onChangeText={setNotaAlteracao}
              placeholder="Ex: Ajuste pedido pelo cliente"
              placeholderTextColor={colors.textSubtle}
              style={styles.input}
            />

            <View style={{ flexDirection: 'row', gap: 10, marginTop: spacing.md }}>
              <AppButton title="Voltar" variant="ghost" onPress={closeModal} style={{ flex: 1 }} />
              <AppButton
                title="Salvar Horário"
                loading={reagendarMutation.isPending}
                onPress={() => reagendarMutation.mutate()}
                style={{ flex: 2 }}
              />
            </View>
          </View>
        </View>
      </Modal>

      {/* Modal No-Show / Cancelar */}
      <Modal
        visible={Boolean(selectedItem && (actionKind === 'noshow' || actionKind === 'cancelar'))}
        transparent
        animationType="slide"
      >
        <View style={styles.modalBackdrop}>
          <View style={styles.modalCard}>
            <View style={styles.modalHeader}>
              <Text style={styles.modalTitle}>
                {actionKind === 'noshow' ? 'Registrar Falta (No-Show)' : 'Cancelar Agendamento'}
              </Text>
              <Pressable onPress={closeModal} style={styles.closeIconBtn} accessibilityLabel="Fechar">
                <X size={20} color={colors.textMain} />
              </Pressable>
            </View>

            <Text style={[styles.inputLabel, { marginTop: spacing.md }]}>
              {actionKind === 'noshow' ? 'Observação (opcional)' : 'Motivo do cancelamento *'}
            </Text>
            <TextInput
              value={motivoTexto}
              onChangeText={setMotivoTexto}
              style={styles.input}
            />

            <View style={{ flexDirection: 'row', gap: 10, marginTop: spacing.md }}>
              <AppButton title="Voltar" variant="ghost" onPress={closeModal} style={{ flex: 1 }} />
              <AppButton
                title="Confirmar"
                variant="danger"
                loading={noShowMutation.isPending || cancelarMutation.isPending}
                onPress={() =>
                  actionKind === 'noshow' ? noShowMutation.mutate() : cancelarMutation.mutate()
                }
                style={{ flex: 2 }}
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
  pageTitle: { color: colors.textMain, fontSize: typography.sizes['2xl'], fontWeight: '800' },
  pageSub: { color: colors.textMuted, fontSize: typography.sizes.sm, marginTop: 2, marginBottom: spacing.lg },
  tabBar: {
    flexDirection: 'row',
    gap: 6,
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgSurface,
    padding: 4,
    marginBottom: spacing.lg,
  },
  tabBtn: {
    flex: 1,
    minHeight: layout.minTouchTarget,
    borderRadius: radius.xs,
    alignItems: 'center',
    justifyContent: 'center',
  },
  tabBtnActive: { backgroundColor: colors.primary },
  tabText: { color: colors.textMain, fontSize: typography.sizes.sm, fontWeight: '700' },
  list: { gap: spacing.md },
  card: {
    borderRadius: radius.md,
    borderWidth: 1,
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgSurface,
    padding: spacing.lg,
  },
  cardTop: { flexDirection: 'row', alignItems: 'center', gap: 8, marginBottom: 6 },
  timeBadge: {
    borderRadius: radius.xs,
    backgroundColor: 'rgba(37, 99, 235, 0.25)',
    paddingHorizontal: 8,
    paddingVertical: 4,
  },
  timeText: { color: colors.accentTextOnDark, fontSize: typography.sizes.sm, fontWeight: '800' },
  dateText: { color: colors.textMuted, fontSize: typography.sizes.xs, fontWeight: '700' },
  balcaoTag: {
    borderRadius: radius.full,
    backgroundColor: colors.bgCard,
    paddingHorizontal: 8,
    paddingVertical: 2,
  },
  balcaoTagText: { color: colors.textMuted, fontSize: 11, fontWeight: '700' },
  clientName: { color: colors.textMain, fontSize: typography.sizes.base, fontWeight: '800' },
  cardTitle: { color: colors.textMain, fontSize: typography.sizes.base, fontWeight: '800' },
  cardMeta: { color: colors.textMuted, fontSize: typography.sizes.sm, marginTop: 2 },
  badgesRow: { flexDirection: 'row', flexWrap: 'wrap', gap: 6, marginTop: spacing.sm },
  infoPill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 4,
    borderRadius: radius.full,
    paddingHorizontal: 8,
    paddingVertical: 3,
  },
  infoPillText: { fontSize: 11, fontWeight: '700' },
  actionsRow: { flexDirection: 'row', alignItems: 'center', gap: 8, marginTop: spacing.md },
  waBtn: {
    width: 48,
    height: 48,
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: 'rgba(16, 185, 129, 0.45)',
    backgroundColor: colors.successBg,
    alignItems: 'center',
    justifyContent: 'center',
  },
  moreBtn: {
    width: 48,
    height: 48,
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: colors.borderHover,
    backgroundColor: colors.bgCard,
    alignItems: 'center',
    justifyContent: 'center',
  },
  inputLabel: {
    color: colors.textMuted,
    fontSize: typography.sizes.xs,
    fontWeight: '700',
    marginBottom: 4,
  },
  input: {
    minHeight: 44,
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: colors.borderHover,
    backgroundColor: colors.bgCard,
    paddingHorizontal: 12,
    color: colors.textMain,
    fontSize: typography.sizes.sm,
    marginBottom: spacing.sm,
  },
  chipPick: {
    minHeight: 40,
    borderRadius: radius.full,
    borderWidth: 1,
    borderColor: colors.borderHover,
    backgroundColor: colors.bgCard,
    paddingHorizontal: 14,
    justifyContent: 'center',
  },
  chipPickActive: { borderColor: colors.accent, backgroundColor: colors.primary },
  chipPickText: { color: colors.textMain, fontSize: typography.sizes.xs, fontWeight: '700' },
  modalBackdrop: {
    flex: 1,
    backgroundColor: 'rgba(0,0,0,0.75)',
    justifyContent: 'flex-end',
  },
  modalCard: {
    borderTopLeftRadius: radius.lg,
    borderTopRightRadius: radius.lg,
    borderWidth: 1,
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgSurface,
    padding: spacing.xl,
  },
  modalHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  modalTitle: { color: colors.textMain, fontSize: typography.sizes.lg, fontWeight: '800' },
  modalSub: { color: colors.textMuted, fontSize: typography.sizes.sm, marginTop: 2 },
  closeIconBtn: {
    width: 44,
    height: 44,
    borderRadius: 22,
    backgroundColor: colors.bgCard,
    alignItems: 'center',
    justifyContent: 'center',
  },
  payGrid: { flexDirection: 'row', flexWrap: 'wrap', gap: 8, marginTop: 4 },
  payBtn: {
    width: '48%',
    minHeight: 48,
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: colors.borderHover,
    backgroundColor: colors.bgCard,
    alignItems: 'center',
    justifyContent: 'center',
    paddingHorizontal: 8,
  },
  payBtnActive: { borderColor: colors.accent, backgroundColor: colors.primary },
  payText: { color: colors.textMain, fontSize: typography.sizes.sm, fontWeight: '700' },
});
