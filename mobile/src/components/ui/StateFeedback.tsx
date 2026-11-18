import React from 'react';
import { ActivityIndicator, StyleSheet, Text, View } from 'react-native';
import { AlertTriangle, Inbox, RefreshCw } from 'lucide-react-native';
import { colors, radius, spacing, typography } from '@shared/theme/tokens';
import { AppButton } from './AppButton';

export function LoadingState({ message = 'Carregando...' }: { message?: string }) {
  return (
    <View style={styles.centerBox} accessibilityRole="progressbar">
      <ActivityIndicator size="large" color={colors.accent} />
      <Text style={styles.mutedText}>{message}</Text>
    </View>
  );
}

export function EmptyState({
  title,
  description,
  actionLabel,
  onAction,
}: {
  title: string;
  description: string;
  actionLabel?: string;
  onAction?: () => void;
}) {
  return (
    <View style={styles.dashedBox}>
      <Inbox size={36} color={colors.textSubtle} />
      <Text style={styles.title}>{title}</Text>
      <Text style={styles.desc}>{description}</Text>
      {actionLabel && onAction && (
        <AppButton title={actionLabel} onPress={onAction} style={{ marginTop: spacing.md }} />
      )}
    </View>
  );
}

export function ErrorState({
  title = 'Não foi possível carregar',
  message,
  onRetry,
}: {
  title?: string;
  message: string;
  onRetry?: () => void;
}) {
  return (
    <View style={styles.errorBox} accessibilityRole="alert">
      <AlertTriangle size={34} color={colors.dangerText} />
      <Text style={styles.title}>{title}</Text>
      <Text style={[styles.desc, { color: '#FECACA' }]}>{message}</Text>
      {onRetry && (
        <AppButton
          title="Tentar novamente"
          variant="secondary"
          icon={<RefreshCw size={16} color={colors.textMain} />}
          onPress={onRetry}
          style={{ marginTop: spacing.md }}
        />
      )}
    </View>
  );
}

const styles = StyleSheet.create({
  centerBox: {
    paddingVertical: spacing['2xl'],
    alignItems: 'center',
    justifyContent: 'center',
    gap: spacing.md,
  },
  mutedText: {
    color: colors.textMuted,
    fontSize: typography.sizes.sm,
  },
  dashedBox: {
    borderRadius: radius.md,
    borderWidth: 1,
    borderStyle: 'dashed',
    borderColor: colors.borderSubtle,
    backgroundColor: colors.bgSurface,
    padding: spacing.xl,
    alignItems: 'center',
    gap: spacing.xs,
  },
  errorBox: {
    borderRadius: radius.md,
    borderWidth: 1,
    borderColor: 'rgba(239, 68, 68, 0.35)',
    backgroundColor: colors.dangerBg,
    padding: spacing.xl,
    alignItems: 'center',
    gap: spacing.xs,
  },
  title: {
    color: colors.textMain,
    fontSize: typography.sizes.base,
    fontWeight: '700',
    textAlign: 'center',
    marginTop: spacing.xs,
  },
  desc: {
    color: colors.textMuted,
    fontSize: typography.sizes.sm,
    textAlign: 'center',
    lineHeight: 20,
  },
});
