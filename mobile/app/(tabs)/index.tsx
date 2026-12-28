import React from 'react';
import {
  Alert,
  Image,
  Linking,
  Pressable,
  RefreshControl,
  ScrollView,
  StyleSheet,
  Text,
  View,
} from 'react-native';
import { useQuery } from '@tanstack/react-query';
import { useRouter } from 'expo-router';
import {
  ArrowRight,
  Clock,
  MapPin,
  MessageCircle,
  Phone,
  Scissors,
  Sparkles,
} from 'lucide-react-native';
import {
  BARBEARIA,
  enderecoLinha1,
  enderecoLinha2,
  mapaUrl,
  telefoneFormatado,
  telefoneUrl,
  whatsappUrl,
} from '@shared/config/barbearia';
import { SafeAreaView } from 'react-native-safe-area-context';
import { colors, radius, spacing, typography } from '@shared/theme/tokens';
import { formatCurrencyBRL } from '@shared/utils/formatters';
import { catalogoApi } from '@/lib/api/endpoints';
import { useAuth } from '@/features/auth/auth-context';
import { AppButton } from '@/components/ui/AppButton';
import { EmptyState, ErrorState, LoadingState } from '@/components/ui/StateFeedback';

export default function HomeScreen() {
  const router = useRouter();
  const { user } = useAuth();

  const healthQuery = useQuery({
    queryKey: ['api-health'],
    queryFn: catalogoApi.verificarConexao,
    retry: false,
  });

  const servicosQuery = useQuery({
    queryKey: ['catalogo', 'servicos'],
    queryFn: () => catalogoApi.listarServicos(true, 50),
  });

  const barbeirosQuery = useQuery({
    queryKey: ['catalogo', 'barbeiros'],
    queryFn: () => catalogoApi.listarBarbeiros(true, 50),
  });

  const isRefreshing =
    servicosQuery.isRefetching || barbeirosQuery.isRefetching || healthQuery.isRefetching;

  function handleRefresh() {
    void healthQuery.refetch();
    void servicosQuery.refetch();
    void barbeirosQuery.refetch();
  }

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      <ScrollView
        contentContainerStyle={styles.container}
        refreshControl={
          <RefreshControl
            refreshing={isRefreshing}
            onRefresh={handleRefresh}
            tintColor={colors.accent}
          />
        }
      >
        {/* Topbar */}
        <View style={styles.topRow}>
          <View style={styles.brandRow}>
            <Image
              source={require('../../assets/simbolo-tenorios.png')}
              style={styles.logoSmall}
              resizeMode="contain"
              accessibilityLabel="Logo Tenório's Barbearia"
            />
            <Text style={styles.brandText}>
              Tenório&apos;s <Text style={{ color: colors.accent }}>Barber</Text>
            </Text>
          </View>

          <View style={styles.statusPill}>
            <View
              style={[
                styles.statusDot,
                {
                  backgroundColor:
                    healthQuery.data === undefined
                      ? colors.textSubtle
                      : healthQuery.data
                        ? colors.success
                        : colors.danger,
                },
              ]}
            />
            <Text style={styles.statusText}>
              {healthQuery.data === undefined
                ? 'Conectando'
                : healthQuery.data
                  ? 'Online'
                  : 'Indisponível'}
            </Text>
          </View>
        </View>

        {/* Hero */}
        <View style={styles.heroCard}>
          <View style={styles.badge}>
            <Sparkles size={14} color={colors.accentTextOnDark} />
            <Text style={styles.badgeText}>Tradição &amp; Agendamento Rápido</Text>
          </View>

          <Text style={styles.heroTitle}>
            Corte preciso, sem fila e{' '}
            <Text style={{ color: colors.accent }}>sem complicação.</Text>
          </Text>
          <Text style={styles.heroSub}>
            Escolha serviço, barbeiro e horário em segundos. Pagamento no local após o atendimento.
          </Text>

          {user?.role === 'ROLE_BARBEIRO' ? (
            <AppButton
              title="Abrir Minha Agenda"
              icon={<Scissors size={18} color="#FFFFFF" />}
              onPress={() => router.push('/agenda')}
              style={{ marginTop: spacing.lg }}
            />
          ) : (
            <AppButton
              title="Agendar Horário"
              icon={<ArrowRight size={18} color="#FFFFFF" />}
              onPress={() => router.push('/agendar')}
              style={{ marginTop: spacing.lg }}
            />
          )}
        </View>

        {/* Serviços */}
        <View style={styles.sectionHeader}>
          <Text style={styles.eyebrow}>Menu de Cuidados</Text>
          <Text style={styles.sectionTitle}>Serviços Disponíveis</Text>
        </View>

        {servicosQuery.isLoading && <LoadingState message="Carregando serviços..." />}
        {servicosQuery.isError && (
          <ErrorState
            message={
              servicosQuery.error instanceof Error
                ? servicosQuery.error.message
                : 'Erro ao carregar serviços.'
            }
            onRetry={() => servicosQuery.refetch()}
          />
        )}
        {servicosQuery.isSuccess && servicosQuery.data.length === 0 && (
          <EmptyState
            title="Nenhum serviço disponível no momento"
            description="Volte em breve para conferir as novidades."
          />
        )}
        {servicosQuery.isSuccess && servicosQuery.data.length > 0 && (
          <View style={styles.list}>
            {servicosQuery.data.map((srv) => (
              <Pressable
                key={srv.id}
                onPress={() =>
                  user?.role === 'ROLE_BARBEIRO'
                    ? router.push('/agenda')
                    : router.push({
                        pathname: '/agendar',
                        params: { servicoId: String(srv.id) },
                      })
                }
                style={({ pressed }) => [styles.card, pressed && styles.cardPressed]}
                accessibilityRole="button"
                accessibilityLabel={`Agendar ${srv.nome}, ${formatCurrencyBRL(srv.preco)}, ${srv.duracaoMinutos} minutos`}
              >
                <View style={styles.cardTop}>
                  <View style={styles.durationPill}>
                    <Clock size={13} color={colors.accentTextOnDark} />
                    <Text style={styles.durationText}>{srv.duracaoMinutos} min</Text>
                  </View>
                  <Text style={styles.priceText}>{formatCurrencyBRL(srv.preco)}</Text>
                </View>

                <Text style={styles.cardTitle}>{srv.nome}</Text>
                <Text style={styles.cardDesc} numberOfLines={2}>
                  {srv.descricao || 'Atendimento personalizado com acabamento de precisão.'}
                </Text>

                <View style={styles.cardFooter}>
                  <Text style={styles.cardCta}>
                    {user?.role === 'ROLE_BARBEIRO' ? 'Ver agenda' : 'Agendar este serviço'}
                  </Text>
                  <ArrowRight size={16} color={colors.accent} />
                </View>
              </Pressable>
            ))}
          </View>
        )}

        {/* Barbeiros */}
        <View style={[styles.sectionHeader, { marginTop: spacing.xl }]}>
          <Text style={styles.eyebrow}>Equipe</Text>
          <Text style={styles.sectionTitle}>Nossos Barbeiros</Text>
        </View>

        {barbeirosQuery.isLoading && <LoadingState message="Carregando equipe..." />}
        {barbeirosQuery.isError && (
          <ErrorState
            message={
              barbeirosQuery.error instanceof Error
                ? barbeirosQuery.error.message
                : 'Erro ao carregar barbeiros.'
            }
            onRetry={() => barbeirosQuery.refetch()}
          />
        )}
        {barbeirosQuery.isSuccess && barbeirosQuery.data.length === 0 && (
          <EmptyState
            title="Nenhum profissional disponível no momento"
            description="Volte em breve para conhecer nossa equipe."
          />
        )}
        {barbeirosQuery.isSuccess && barbeirosQuery.data.length > 0 && (
          <View style={styles.list}>
            {barbeirosQuery.data.map((barbeiro) => {
              const iniciais = barbeiro.nome
                .split(' ')
                .filter(Boolean)
                .slice(0, 2)
                .map((p) => p[0]?.toUpperCase() ?? '')
                .join('');

              return (
                <Pressable
                  key={barbeiro.id}
                  onPress={() =>
                    user?.role === 'ROLE_BARBEIRO'
                      ? router.push('/agenda')
                      : router.push({
                          pathname: '/agendar',
                          params: { barbeiroId: String(barbeiro.id) },
                        })
                  }
                  style={({ pressed }) => [styles.barberCard, pressed && styles.cardPressed]}
                  accessibilityRole="button"
                >
                  <View style={styles.barberInfo}>
                    <View style={styles.avatar}>
                      <Text style={styles.avatarText}>{iniciais || 'TB'}</Text>
                    </View>
                    <View style={{ flex: 1 }}>
                      <Text style={styles.cardTitle}>{barbeiro.nome}</Text>
                      <Text style={styles.barberStatus}>● Disponível para agendamento</Text>
                    </View>
                  </View>
                  <ArrowRight size={18} color={colors.accent} />
                </Pressable>
              );
            })}
          </View>
        )}

        {/* Localização, horário e contato */}
        <View style={[styles.sectionHeader, { marginTop: spacing.xl }]}>
          <Text style={styles.eyebrow}>Visite-nos</Text>
          <Text style={styles.sectionTitle}>Onde Estamos</Text>
        </View>

        <View style={styles.list}>
          <View style={styles.card}>
            <View style={styles.infoHeader}>
              <MapPin size={18} color={colors.accent} />
              <Text style={styles.cardTitle}>Endereço</Text>
            </View>
            <Text style={styles.infoText}>{enderecoLinha1()}</Text>
            <Text style={styles.infoText}>{enderecoLinha2()}</Text>
            <AppButton
              title="Ver no mapa"
              variant="secondary"
              icon={<ArrowRight size={16} color={colors.textMain} />}
              onPress={() => abrirLink(mapaUrl())}
              style={{ marginTop: spacing.md }}
            />
          </View>

          <View style={styles.card}>
            <View style={styles.infoHeader}>
              <Clock size={18} color={colors.accent} />
              <Text style={styles.cardTitle}>Horário de Funcionamento</Text>
            </View>
            {BARBEARIA.horarios.map((h) => (
              <View key={h.dias} style={styles.horarioRow}>
                <Text style={styles.infoText}>{h.dias}</Text>
                <Text
                  style={[
                    styles.horarioValor,
                    h.horario === 'Fechado' && { color: colors.textSubtle },
                  ]}
                >
                  {h.horario}
                </Text>
              </View>
            ))}
          </View>

          <View style={styles.card}>
            <View style={styles.infoHeader}>
              <Phone size={18} color={colors.accent} />
              <Text style={styles.cardTitle}>Contato</Text>
            </View>
            <Pressable
              onPress={() => abrirLink(telefoneUrl())}
              accessibilityRole="link"
              accessibilityLabel={`Ligar para ${telefoneFormatado()}`}
              style={styles.telefoneLink}
            >
              <Text style={styles.horarioValor}>{telefoneFormatado()}</Text>
            </Pressable>
            <AppButton
              title="Chamar no WhatsApp"
              icon={<MessageCircle size={16} color="#FFFFFF" />}
              onPress={() => abrirLink(whatsappUrl("Olá! Vim pelo app da Tenório's Barbearia."))}
              style={{ marginTop: spacing.md }}
            />
          </View>
        </View>
      </ScrollView>
    </SafeAreaView>
  );
}

function abrirLink(url: string) {
  void Linking.openURL(url).catch(() => {
    Alert.alert('Não foi possível abrir', 'Tente novamente ou entre em contato pelo telefone.');
  });
}

const styles = StyleSheet.create({
  infoHeader: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.sm,
    marginBottom: spacing.sm,
  },
  infoText: {
    color: colors.textMuted,
    fontSize: typography.sizes.sm,
    lineHeight: 20,
  },
  horarioRow: {
    flexDirection: 'row',
    justifyContent: 'space-between',
    alignItems: 'center',
    paddingVertical: spacing.sm,
    borderBottomWidth: 1,
    borderBottomColor: colors.borderSubtle,
  },
  horarioValor: {
    color: colors.textMain,
    fontSize: typography.sizes.sm,
    fontWeight: '700',
  },
  telefoneLink: {
    minHeight: 44,
    justifyContent: 'center',
  },
  safeArea: {
    flex: 1,
    backgroundColor: colors.bgBase,
  },
  container: {
    padding: spacing.lg,
    paddingBottom: spacing['2xl'],
  },
  topRow: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: spacing.lg,
  },
  brandRow: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 10,
  },
  logoSmall: {
    width: 38,
    height: 38,
  },
  brandText: {
    color: colors.textMain,
    fontSize: typography.sizes.lg,
    fontWeight: '800',
  },
  statusPill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    borderRadius: radius.full,
    borderWidth: 1,
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgSurface,
    paddingHorizontal: 10,
    paddingVertical: 5,
  },
  statusDot: {
    width: 8,
    height: 8,
    borderRadius: 4,
  },
  statusText: {
    color: colors.textMuted,
    fontSize: typography.sizes.xs,
    fontWeight: '600',
  },
  heroCard: {
    borderRadius: radius.lg,
    borderWidth: 1,
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgSurface,
    padding: spacing.xl,
    marginBottom: spacing.xl,
  },
  badge: {
    alignSelf: 'flex-start',
    flexDirection: 'row',
    alignItems: 'center',
    gap: 6,
    borderRadius: radius.full,
    backgroundColor: 'rgba(37, 99, 235, 0.16)',
    borderWidth: 1,
    borderColor: 'rgba(56, 189, 248, 0.35)',
    paddingHorizontal: 12,
    paddingVertical: 5,
    marginBottom: spacing.md,
  },
  badgeText: {
    color: colors.accentTextOnDark,
    fontSize: typography.sizes.xs,
    fontWeight: '700',
  },
  heroTitle: {
    color: colors.textMain,
    fontSize: typography.sizes['2xl'],
    fontWeight: '800',
    lineHeight: 30,
  },
  heroSub: {
    color: colors.textMuted,
    fontSize: typography.sizes.sm,
    marginTop: spacing.sm,
    lineHeight: 20,
  },
  sectionHeader: {
    marginBottom: spacing.md,
  },
  eyebrow: {
    color: colors.accent,
    fontSize: typography.sizes.xs,
    fontWeight: '800',
    textTransform: 'uppercase',
    letterSpacing: 1,
  },
  sectionTitle: {
    color: colors.textMain,
    fontSize: typography.sizes.xl,
    fontWeight: '800',
    marginTop: 2,
  },
  list: {
    gap: spacing.md,
  },
  card: {
    borderRadius: radius.md,
    borderWidth: 1,
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgSurface,
    padding: spacing.lg,
  },
  cardPressed: {
    borderColor: colors.accent,
    backgroundColor: colors.bgCard,
  },
  cardTop: {
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    marginBottom: spacing.sm,
  },
  durationPill: {
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    borderRadius: radius.full,
    backgroundColor: 'rgba(37, 99, 235, 0.18)',
    paddingHorizontal: 10,
    paddingVertical: 4,
  },
  durationText: {
    color: colors.accentTextOnDark,
    fontSize: typography.sizes.xs,
    fontWeight: '700',
  },
  priceText: {
    color: colors.accent,
    fontSize: typography.sizes.lg,
    fontWeight: '800',
  },
  cardTitle: {
    color: colors.textMain,
    fontSize: typography.sizes.base,
    fontWeight: '700',
  },
  cardDesc: {
    color: colors.textMuted,
    fontSize: typography.sizes.sm,
    marginTop: 4,
    lineHeight: 20,
  },
  cardFooter: {
    marginTop: spacing.md,
    paddingTop: spacing.sm,
    borderTopWidth: 1,
    borderTopColor: colors.borderSubtle,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  cardCta: {
    color: colors.accentTextOnDark,
    fontSize: typography.sizes.sm,
    fontWeight: '700',
  },
  barberCard: {
    minHeight: 72,
    borderRadius: radius.md,
    borderWidth: 1,
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgSurface,
    padding: spacing.lg,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
    gap: spacing.md,
  },
  barberInfo: {
    flex: 1,
    flexDirection: 'row',
    alignItems: 'center',
    gap: spacing.md,
  },
  avatar: {
    width: 46,
    height: 46,
    borderRadius: 23,
    borderWidth: 1,
    borderColor: 'rgba(56, 189, 248, 0.5)',
    backgroundColor: 'rgba(37, 99, 235, 0.2)',
    alignItems: 'center',
    justifyContent: 'center',
  },
  avatarText: {
    color: colors.accentTextOnDark,
    fontSize: typography.sizes.sm,
    fontWeight: '800',
  },
  barberStatus: {
    color: colors.successText,
    fontSize: typography.sizes.xs,
    fontWeight: '600',
    marginTop: 2,
  },
});
