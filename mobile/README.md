# Tenório's Barber — App Mobile (React Native / Expo)

App mobile do projeto compartilhando tipos, design tokens e formatadores com a web através da pasta `../shared/` (**Opção A**).

## Como rodar em desenvolvimento

1. Garanta que o **backend Spring Boot** esteja rodando na porta `8080`:
   ```powershell
   cd ..\backend
   .\mvnw.cmd spring-boot:run
   ```
2. Em outro terminal, dentro da pasta `mobile/`:
   ```powershell
   npx expo start
   ```
3. Abra no **Expo Go** (Android/iOS) lendo o QR Code ou pressione `a` para emulador Android.

## Conexão com a API local no celular físico

- Emulador Android usa `http://10.0.2.2:8080/api` automaticamente.
- No **Expo Go** em celular físico na mesma rede Wi-Fi, o app detecta o IP do seu PC automaticamente via `hostUri`.
- Se precisar ajustar manualmente, vá na aba **Conta → Conexão com o Servidor** dentro do próprio app ou defina `EXPO_PUBLIC_API_URL` no `.env`.

> **Dica Windows (se `npm` ou `expo` demorarem na rede):** caso sua rede tenha instabilidade IPv4/IPv6 ao acessar o registro npm, rode com:
> `$env:NODE_OPTIONS="--network-family-autoselection-attempt-timeout=1000"`
