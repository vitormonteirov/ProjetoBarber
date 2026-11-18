import React from 'react';
import { Tabs } from 'expo-router';
import { CalendarPlus, Clock, Home, Scissors, User } from 'lucide-react-native';
import { useSafeAreaInsets } from 'react-native-safe-area-context';
import { colors } from '@shared/theme/tokens';
import { useAuth } from '@/features/auth/auth-context';

export default function TabsLayout() {
  const { user } = useAuth();
  const insets = useSafeAreaInsets();

  const isOperacional = user?.role === 'ROLE_BARBEIRO' || user?.role === 'ROLE_GESTOR';
  const isBarbeiro = user?.role === 'ROLE_BARBEIRO';

  return (
    <Tabs
      screenOptions={{
        headerShown: false,
        sceneStyle: { backgroundColor: colors.bgBase },
        tabBarActiveTintColor: colors.accent,
        tabBarInactiveTintColor: colors.textSubtle,
        tabBarStyle: {
          backgroundColor: colors.bgSurface,
          borderTopColor: colors.borderSubtle,
          borderTopWidth: 1,
          height: 60 + Math.max(insets.bottom, 6),
          paddingTop: 6,
          paddingBottom: Math.max(insets.bottom, 8),
        },
        tabBarLabelStyle: {
          fontSize: 12,
          fontWeight: '600',
        },
      }}
    >
      <Tabs.Screen
        name="index"
        options={{
          title: 'Início',
          tabBarIcon: ({ color, size }) => <Home size={size} color={color} />,
        }}
      />

      <Tabs.Screen
        name="agendar"
        options={{
          title: 'Agendar',
          href: isBarbeiro ? null : undefined,
          tabBarIcon: ({ color, size }) => <CalendarPlus size={size} color={color} />,
        }}
      />

      <Tabs.Screen
        name="meus-horarios"
        options={{
          title: 'Horários',
          href: isOperacional ? null : undefined,
          tabBarIcon: ({ color, size }) => <Clock size={size} color={color} />,
        }}
      />

      <Tabs.Screen
        name="agenda"
        options={{
          title: 'Agenda',
          href: isOperacional ? undefined : null,
          tabBarIcon: ({ color, size }) => <Scissors size={size} color={color} />,
        }}
      />

      <Tabs.Screen
        name="conta"
        options={{
          title: 'Conta',
          tabBarIcon: ({ color, size }) => <User size={size} color={color} />,
        }}
      />
    </Tabs>
  );
}
