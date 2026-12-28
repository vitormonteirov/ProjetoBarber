import React, { useEffect, useRef, useState } from 'react';
import {
  Alert,
  Linking,
  Pressable,
  ScrollView,
  StyleSheet,
  Text,
  TextInput,
  View,
} from 'react-native';
import { useQueryClient } from '@tanstack/react-query';
import { useRouter } from 'expo-router';
import { LogOut, Server, ShieldCheck, Trash2, User } from 'lucide-react-native';
import { SafeAreaView } from 'react-native-safe-area-context';
import { colors, layout, radius, spacing, typography } from '@shared/theme/tokens';
import { FALHAS_PARA_SUGERIR_RECUPERACAO, obterEsperaLoginSegundos } from '@shared/utils/login';
import { ApiError } from '@/lib/api/client';
import { getApiBaseUrl, setCustomApiBaseUrl } from '@/lib/api/config';
import { authApi } from '@/lib/api/endpoints';
import { getRoleLabel, useAuth } from '@/features/auth/auth-context';
import { AppButton } from '@/components/ui/AppButton';

type AuthMode = 'login' | 'register';

/** URL pública da Política de Privacidade (página /privacidade do site). */
const PRIVACY_POLICY_URL =
  process.env.EXPO_PUBLIC_PRIVACY_POLICY_URL?.trim() || 'https://tenoriosbarber.com.br/privacidade';

async function abrirPoliticaPrivacidade() {
  try {
    await Linking.openURL(PRIVACY_POLICY_URL);
  } catch {
    Alert.alert('Política de Privacidade', `Acesse: ${PRIVACY_POLICY_URL}`);
  }
}

export default function ContaScreen() {
  const router = useRouter();
  const queryClient = useQueryClient();
  const { user, login, registrar, logout, excluirConta } = useAuth();

  const [mode, setMode] = useState<AuthMode>('login');
  const [nome, setNome] = useState('');
  const [telefone, setTelefone] = useState('');
  const [email, setEmail] = useState('');
  const [senha, setSenha] = useState('');
  const [submitting, setSubmitting] = useState(false);
  const [enviandoRecuperacao, setEnviandoRecuperacao] = useState(false);
  const falhasLogin = useRef({ email: '', total: 0 });

  const [showExcluirConta, setShowExcluirConta] = useState(false);
  const [senhaExclusao, setSenhaExclusao] = useState('');
  const [excluindo, setExcluindo] = useState(false);

  const [showServerConfig, setShowServerConfig] = useState(false);
  const [apiUrlInput, setApiUrlInput] = useState(() => getApiBaseUrl());

  useEffect(() => {
    setApiUrlInput(getApiBaseUrl());
  }, [showServerConfig]);

  async function handleEsqueciSenha() {
    const trimmedEmail = email.trim();
    if (!trimmedEmail || !trimmedEmail.includes('@')) {
      Alert.alert('Esqueci minha senha', 'Digite o e-mail da sua conta no campo acima e toque novamente.');
      return;
    }
    setEnviandoRecuperacao(true);
    try {
      await authApi.esqueciSenha(trimmedEmail);
      Alert.alert(
        'Verifique seu e-mail',
        `Se existir uma conta com ${trimmedEmail}, enviamos um link para criar uma nova senha (válido por 30 minutos). ` +
          'Não chegou? Confira o spam ou peça ajuda na barbearia.',
      );
    } catch (err) {
      Alert.alert('Não foi possível enviar', err instanceof Error ? err.message : 'Tente novamente em instantes.');
    } finally {
      setEnviandoRecuperacao(false);
    }
  }

  async function handleAuth() {
    const trimmedEmail = email.trim();
    if (!trimmedEmail || !trimmedEmail.includes('@')) {
      Alert.alert('Dados inválidos', 'Informe um e-mail válido.');
      return;
    }
    if (senha.length < 8) {
      Alert.alert('Dados inválidos', 'A senha deve conter pelo menos 8 caracteres.');
      return;
    }
    if (mode === 'register' && nome.trim().length < 2) {
      Alert.alert('Dados inválidos', 'Informe seu nome completo.');
      return;
    }
    const telefoneDigitos = telefone.replace(/\D/g, '');
    if (mode === 'register' && telefoneDigitos.length < 10) {
      Alert.alert('Dados inválidos', 'Informe um telefone/WhatsApp válido com DDD (ex.: 11 99999-8888).');
      return;
    }

    setSubmitting(true);
    try {
      const logged =
        mode === 'login'
          ? await login({ email: trimmedEmail, senha })
          : await registrar({
              nome: nome.trim(),
              email: trimmedEmail,
              senha,
              telefone: telefoneDigitos,
            });

      if (logged.role === 'ROLE_BARBEIRO' || logged.role === 'ROLE_GESTOR') {
        router.replace('/agenda');
      } else {
        router.replace('/meus-horarios');
      }
    } catch (err) {
      const mensagem = err instanceof Error ? err.message : 'Verifique suas credenciais.';
      const emEspera = err instanceof ApiError && obterEsperaLoginSegundos(err.payload) !== null;
      if (mode === 'login' && err instanceof ApiError && err.status === 401) {
        const chave = trimmedEmail.toLowerCase();
        const anterior = falhasLogin.current;
        falhasLogin.current = { email: chave, total: anterior.email === chave ? anterior.total + 1 : 1 };
      }
      const sugerirRecuperacao =
        mode === 'login' &&
        (emEspera ||
          (falhasLogin.current.email === trimmedEmail.toLowerCase() &&
            falhasLogin.current.total >= FALHAS_PARA_SUGERIR_RECUPERACAO));
      if (sugerirRecuperacao) {
        Alert.alert('Não foi possível entrar', mensagem, [
          { text: 'Fechar', style: 'cancel' },
          { text: 'Esqueci minha senha', onPress: () => void handleEsqueciSenha() },
        ]);
      } else {
        Alert.alert('Não foi possível entrar', mensagem);
      }
    } finally {
      setSubmitting(false);
    }
  }

  function confirmarExclusaoConta() {
    if (!senhaExclusao) {
      Alert.alert('Senha obrigatória', 'Informe sua senha atual para confirmar.');
      return;
    }
    Alert.alert(
      'Excluir conta definitivamente?',
      'Seus dados pessoais serão removidos e seus próximos horários cancelados. Esta ação não pode ser desfeita.',
      [
        { text: 'Voltar', style: 'cancel' },
        { text: 'Excluir', style: 'destructive', onPress: () => void handleExcluirConta() },
      ],
    );
  }

  async function handleExcluirConta() {
    setExcluindo(true);
    try {
      await excluirConta(senhaExclusao);
      setSenhaExclusao('');
      setShowExcluirConta(false);
      Alert.alert('Conta excluída', 'Sua conta foi excluída e seus dados pessoais foram anonimizados.');
    } catch (err) {
      Alert.alert(
        'Não foi possível excluir a conta',
        err instanceof Error ? err.message : 'Tente novamente.',
      );
    } finally {
      setExcluindo(false);
    }
  }

  async function handleSaveServer() {
    if (!__DEV__) return;
    try {
      await logout();
      const finalUrl = await setCustomApiBaseUrl(apiUrlInput);
      setApiUrlInput(finalUrl);
      queryClient.clear();
      Alert.alert(
        'Servidor atualizado',
        `Sessão encerrada por segurança. Usando API em:\n${finalUrl}`,
      );
    } catch (err) {
      Alert.alert('URL inválida', err instanceof Error ? err.message : 'Informe uma URL válida.');
    }
  }

  return (
    <SafeAreaView style={styles.safeArea} edges={['top']}>
      <ScrollView contentContainerStyle={styles.container}>
        <Text style={styles.pageTitle}>Minha Conta</Text>
        <Text style={styles.pageSub}>
          {user ? 'Dados do seu acesso atual.' : 'Entre como cliente, barbeiro ou gestor.'}
        </Text>

        {user ? (
          <View style={styles.card}>
            <View style={styles.profileHeader}>
              <View style={styles.avatar}>
                <User size={24} color={colors.accentTextOnDark} />
              </View>
              <View style={{ flex: 1 }}>
                <Text style={styles.userName}>{user.nome}</Text>
                <Text style={styles.userEmail}>{user.email}</Text>
                <View style={styles.rolePill}>
                  <ShieldCheck size={13} color={colors.accentTextOnDark} />
                  <Text style={styles.roleText}>{getRoleLabel(user.role)}</Text>
                </View>
              </View>
            </View>

            {user.role === 'ROLE_GESTOR' && (
              <View style={styles.infoBanner}>
                <Text style={styles.infoBannerText}>
                  No celular você acompanha a Agenda Geral e baixa de atendimentos. Relatórios financeiros, comissões e cadastros completos ficam no Painel Web.
                </Text>
              </View>
            )}

            <AppButton
              title="Sair da Conta"
              variant="danger"
              icon={<LogOut size={16} color="#FFFFFF" />}
              onPress={() => void logout()}
              style={{ marginTop: spacing.lg }}
            />

            {/* Autoexclusão de conta (LGPD / exigência App Store e Google Play) — apenas clientes */}
            {user.role === 'ROLE_CLIENTE' && (
              <View style={styles.dangerZone}>
                <Pressable
                  onPress={() => setShowExcluirConta((prev) => !prev)}
                  style={styles.serverToggle}
                  accessibilityRole="button"
                >
                  <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
                    <Trash2 size={16} color={colors.danger} />
                    <Text style={styles.dangerTitle}>Excluir minha conta</Text>
                  </View>
                  <Text style={styles.serverLink}>{showExcluirConta ? 'Ocultar' : 'Abrir'}</Text>
                </Pressable>

                {showExcluirConta && (
                  <View style={{ marginTop: spacing.sm }}>
                    <Text style={styles.infoBannerText}>
                      Seus dados pessoais (nome, e-mail e telefone) serão removidos de forma definitiva e
                      seus próximos horários serão cancelados.
                    </Text>
                    <Text style={[styles.label, { marginTop: spacing.md }]}>Senha atual</Text>
                    <TextInput
                      value={senhaExclusao}
                      onChangeText={setSenhaExclusao}
                      secureTextEntry
                      autoCapitalize="none"
                      maxLength={72}
                      placeholder="Confirme sua senha"
                      placeholderTextColor={colors.textSubtle}
                      style={styles.input}
                    />
                    <AppButton
                      title="Excluir definitivamente"
                      variant="danger"
                      loading={excluindo}
                      onPress={confirmarExclusaoConta}
                    />
                  </View>
                )}
              </View>
            )}
          </View>
        ) : (
          <View style={styles.card}>
            <View style={styles.tabs}>
              <Pressable
                onPress={() => setMode('login')}
                style={[styles.tabBtn, mode === 'login' && styles.tabBtnActive]}
              >
                <Text style={styles.tabText}>Já tenho conta</Text>
              </Pressable>
              <Pressable
                onPress={() => setMode('register')}
                style={[styles.tabBtn, mode === 'register' && styles.tabBtnActive]}
              >
                <Text style={styles.tabText}>Criar conta</Text>
              </Pressable>
            </View>

            {mode === 'register' && (
              <>
                <Text style={styles.label}>Nome completo</Text>
                <TextInput
                  value={nome}
                  onChangeText={setNome}
                  placeholder="Ex: Lucas Silva"
                  placeholderTextColor={colors.textSubtle}
                  style={styles.input}
                />

                <Text style={styles.label}>WhatsApp / Telefone</Text>
                <TextInput
                  value={telefone}
                  onChangeText={setTelefone}
                  keyboardType="phone-pad"
                  placeholder="(11) 99999-8888"
                  placeholderTextColor={colors.textSubtle}
                  style={styles.input}
                />
              </>
            )}

            <Text style={styles.label}>E-mail</Text>
            <TextInput
              value={email}
              onChangeText={setEmail}
              keyboardType="email-address"
              autoCapitalize="none"
              placeholder="seu@email.com"
              placeholderTextColor={colors.textSubtle}
              style={styles.input}
            />

            <Text style={styles.label}>Senha</Text>
            <TextInput
              value={senha}
              onChangeText={setSenha}
              secureTextEntry
              placeholder="Mínimo 8 caracteres"
              placeholderTextColor={colors.textSubtle}
              style={styles.input}
            />

            {mode === 'login' && (
              <Pressable
                onPress={() => void handleEsqueciSenha()}
                disabled={enviandoRecuperacao}
                accessibilityRole="button"
                accessibilityLabel="Esqueci minha senha"
                style={styles.forgotLink}
              >
                <Text style={styles.serverLink}>
                  {enviandoRecuperacao ? 'Enviando...' : 'Esqueci minha senha'}
                </Text>
              </Pressable>
            )}

            <AppButton
              title={mode === 'login' ? 'Entrar' : 'Criar conta e continuar'}
              loading={submitting}
              onPress={() => void handleAuth()}
              style={{ marginTop: spacing.sm }}
            />
          </View>
        )}

        {/* Política de Privacidade acessível sem login (LGPD art. 9º; exigência App Store/Google Play) */}
        <Pressable
          onPress={() => void abrirPoliticaPrivacidade()}
          accessibilityRole="link"
          style={styles.privacyLink}
        >
          <Text style={styles.privacyLinkText}>Política de Privacidade</Text>
        </Pressable>

        {/* Configuração opcional do backend local disponível apenas em builds de desenvolvimento */}
        {__DEV__ && (
          <View style={[styles.card, { marginTop: spacing.lg }]}>
            <Pressable
              onPress={() => setShowServerConfig((prev) => !prev)}
              style={styles.serverToggle}
            >
              <View style={{ flexDirection: 'row', alignItems: 'center', gap: 8 }}>
                <Server size={18} color={colors.accent} />
                <Text style={styles.serverTitle}>Conexão com o Servidor (Dev)</Text>
              </View>
              <Text style={styles.serverLink}>{showServerConfig ? 'Ocultar' : 'Ajustar'}</Text>
            </Pressable>

            <Text style={styles.serverCurrent}>Atual: {getApiBaseUrl()}</Text>

            {showServerConfig && (
              <View style={{ marginTop: spacing.md }}>
                <Text style={styles.label}>
                  URL da API (use o IP do seu PC na rede Wi-Fi no celular físico)
                </Text>
                <TextInput
                  value={apiUrlInput}
                  onChangeText={setApiUrlInput}
                  autoCapitalize="none"
                  autoCorrect={false}
                  placeholder="http://192.168.0.15:8080/api"
                  placeholderTextColor={colors.textSubtle}
                  style={styles.input}
                />
                <View style={{ flexDirection: 'row', gap: 8 }}>
                  <AppButton
                    title="Padrão Automático"
                    variant="ghost"
                    onPress={async () => {
                      await logout();
                      const def = await setCustomApiBaseUrl(null);
                      setApiUrlInput(def);
                      queryClient.clear();
                    }}
                    style={{ flex: 1 }}
                  />
                  <AppButton
                    title="Salvar URL"
                    variant="secondary"
                    onPress={() => void handleSaveServer()}
                    style={{ flex: 1 }}
                  />
                </View>
              </View>
            )}
          </View>
        )}
      </ScrollView>
    </SafeAreaView>
  );
}

const styles = StyleSheet.create({
  safeArea: { flex: 1, backgroundColor: colors.bgBase },
  container: { padding: spacing.lg, paddingBottom: spacing['2xl'] },
  pageTitle: { color: colors.textMain, fontSize: typography.sizes['2xl'], fontWeight: '800' },
  pageSub: { color: colors.textMuted, fontSize: typography.sizes.sm, marginTop: 2, marginBottom: spacing.lg },
  card: {
    borderRadius: radius.md,
    borderWidth: 1,
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgSurface,
    padding: spacing.lg,
  },
  profileHeader: { flexDirection: 'row', alignItems: 'center', gap: spacing.md },
  avatar: {
    width: 54,
    height: 54,
    borderRadius: 27,
    backgroundColor: 'rgba(37, 99, 235, 0.2)',
    borderWidth: 1,
    borderColor: 'rgba(56, 189, 248, 0.5)',
    alignItems: 'center',
    justifyContent: 'center',
  },
  userName: { color: colors.textMain, fontSize: typography.sizes.lg, fontWeight: '800' },
  userEmail: { color: colors.textMuted, fontSize: typography.sizes.xs, marginTop: 2 },
  rolePill: {
    alignSelf: 'flex-start',
    flexDirection: 'row',
    alignItems: 'center',
    gap: 5,
    marginTop: 6,
    borderRadius: radius.full,
    backgroundColor: 'rgba(37, 99, 235, 0.2)',
    paddingHorizontal: 10,
    paddingVertical: 3,
  },
  roleText: { color: colors.accentTextOnDark, fontSize: 11, fontWeight: '800' },
  infoBanner: {
    marginTop: spacing.md,
    borderRadius: radius.sm,
    backgroundColor: colors.bgCard,
    borderWidth: 1,
    borderColor: colors.borderHover,
    padding: spacing.md,
  },
  infoBannerText: { color: colors.textMuted, fontSize: typography.sizes.xs, lineHeight: 18 },
  tabs: {
    flexDirection: 'row',
    gap: 6,
    borderRadius: radius.sm,
    backgroundColor: colors.bgBase,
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
  label: { color: colors.textMuted, fontSize: typography.sizes.xs, fontWeight: '700', marginBottom: 4 },
  input: {
    minHeight: 46,
    borderRadius: radius.sm,
    borderWidth: 1,
    borderColor: colors.borderHover,
    backgroundColor: colors.bgCard,
    paddingHorizontal: 12,
    color: colors.textMain,
    fontSize: typography.sizes.base,
    marginBottom: spacing.md,
  },
  serverToggle: {
    minHeight: layout.minTouchTarget,
    flexDirection: 'row',
    alignItems: 'center',
    justifyContent: 'space-between',
  },
  serverTitle: { color: colors.textMain, fontSize: typography.sizes.sm, fontWeight: '700' },
  serverLink: { color: colors.accentTextOnDark, fontSize: typography.sizes.xs, fontWeight: '700' },
  serverCurrent: { color: colors.textSubtle, fontSize: typography.sizes.xs },
  dangerZone: {
    marginTop: spacing.lg,
    borderTopWidth: 1,
    borderTopColor: colors.borderSubtle,
    paddingTop: spacing.md,
  },
  dangerTitle: { color: colors.danger, fontSize: typography.sizes.sm, fontWeight: '700' },
  forgotLink: { alignSelf: 'flex-end', minHeight: 44, justifyContent: 'center', marginTop: -spacing.xs },
  privacyLink: {
    minHeight: layout.minTouchTarget,
    alignItems: 'center',
    justifyContent: 'center',
    marginTop: spacing.md,
  },
  privacyLinkText: {
    color: colors.accentTextOnDark,
    fontSize: typography.sizes.sm,
    fontWeight: '700',
    textDecorationLine: 'underline',
  },
});
