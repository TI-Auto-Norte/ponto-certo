# Ponto Certo — lembrete e conferência de ponto

App Android (Kotlin + Jetpack Compose + Material 3) que lê no Gmail os comprovantes de
marcação de ponto (TOTVS Clock In / Carol), lança as batidas automaticamente e lembra
você de cumprir os horários.

## Funcionalidades

**Pedido original**
- Configuração de **carga horária semanal**, dias de trabalho, **entrada**, **início e tempo de almoço**,
  **saída** e **tolerância**.
- **Conta de e-mail** para buscar os comprovantes: Google (OAuth, somente leitura) ou IMAP com senha de app.
- **Alarmes** antes de cada batida (antecedência configurável).
- Botão **Atualizar** para buscar as batidas na hora.
- **Busca automática**: ao chegar o horário de uma batida, o app procura o comprovante a cada
  **10 min** (5/10/15/20/30) até encontrá-lo ou até o fim da janela (30 min a 3h). Pode ser desligada.
- **Exclusão manual** da batida (com "Desfazer"). Uma batida excluída não volta na próxima busca.
- Busca do dia, com opção de **quantos dias para trás** buscar (0 a 30).
- **Layouts alternativos**: 11 temas de cores (Auto Norte — padrão, Halo, Bem-estar e Halden — inspirados em shots do Dribbble —, Neon, Aurora, Solar, Oceano, Floresta, Grafite e
  Material You), 3 layouts da tela inicial (Arrojado, Linha do tempo, Compacto) e modo claro/escuro/sistema.
- Responsivo: barra inferior no celular e trilho lateral com grade de 2 colunas em tablet ou paisagem.

**Widgets**
- **Próxima batida (2×1)**: próxima batida com horário previsto, horas trabalhadas ao vivo e um ponto de status.
- **Meu dia (4×2)**: horas trabalhadas, quanto falta, saída prevista, as 4 batidas do dia, botão Atualizar e uma
  carinha de humor: 😊 em dia · 😐 na hora de bater · 😠 atrasado · 🤬 mais de 30 min de atraso.
- Os dois seguem o tema escolhido no app. Eles se atualizam a cada batida encontrada, lançada ou excluída,
  a cada mudança nas configurações e nos horários em que a carinha muda. As horas correm ao vivo pelo cronômetro do sistema.
- Para regenerar as pré-visualizações: `./gradlew recordPaparazziDebug --tests '*WidgetPreviewTest*'`.

**Extras incluídos**
- Contador de horas trabalhadas ao vivo, com anel de progresso, **saldo do dia** e **saída prevista**
  (recalculada com as batidas reais).
- **Volta do almoço inteligente**: o lembrete usa a hora real em que você saiu para almoçar.
- **Alerta de atraso** quando passa da tolerância sem comprovante, e notificação **"batida registrada"**.
- **Alerta de hora extra** ao chegar a 2h além da jornada.
- Avisos de **interjornada < 11h** e **intervalo < 1h** (CLT).
- **Lançamento manual** de batida, em qualquer dia.
- **Histórico** de 7, 30 ou 90 dias, com **banco de horas**, gráfico por dia e detalhes de cada dia.
- **Exportar CSV** das batidas.
- **Testar leitor**: cole o texto de um comprovante e veja o que o app reconhece.
- Leitura de **PDF anexado** ao e-mail, quando o comprovante vier assim.
- Painel de **permissões** (notificações, alarmes exatos e bateria).

## Como o comprovante é lido
`email/PunchEmailParser.kt` procura no assunto, no corpo (HTML ou texto) e nos PDFs anexos
padrões como `18/12/2026 08:01`, `Data: 18/12/2026 Hora: 08:01`, `às 08:01:33` e ISO
`2026-12-18T08:01`. Ele dá preferência a trechos perto de "marcação", "registro" ou "batida",
ignora datas de "emissão" e "envio" e extrai o **NSR**. Se nada for encontrado, pode usar a
hora de recebimento do e-mail (opção nas configurações).

Ajuste os filtros em **Ajustes → Conta de e-mail**:
- *Assunto contém*: padrão `comprovante, clock-in` (assunto real: "Carol: Comprovante Clock-In")
- *Remetente contém*: padrão `carol` (remetente real: naoresponda@carol.ai)

No formato Clock-In (`NSR: 100003 … DATA: 17/12/2026 HORA: 19:58`), cada bloco do e-mail vira uma batida.
O NSR evita duplicidade, mesmo que o comprovante chegue mais de uma vez.

## Onde o app procura
Em **Ajustes → Conta de e-mail → Onde procurar**:
- **Vazio (padrão): todos os e-mails**, incluindo arquivados e com marcadores. Spam e lixeira ficam de fora.
  - IMAP: usa a pasta "Todos os e-mails" do Gmail, encontrada pelo atributo `\All`
    (funciona em qualquer idioma). Se ela não existir, usa a Caixa de entrada.
  - Google (OAuth): busca sem restrição de marcador.
- **Pasta ou marcador específico**: digite o nome ou toque em **Escolher** para listar as pastas
  da conta. Com IMAP, o remetente também é filtrado no servidor, para não baixar a pasta inteira.

## Conectar o Gmail

### Opção A: IMAP com senha de app (mais simples)
1. Na conta Google, ative a **verificação em duas etapas**.
2. Gere uma senha em <https://myaccount.google.com/apppasswords>.
3. No app: Ajustes → Conta de e-mail → **IMAP**, informe o e-mail e a senha de app.
   A senha fica criptografada no aparelho (EncryptedSharedPreferences).

> Contas Google Workspace corporativas podem ter o IMAP ou as senhas de app bloqueados pelo
> administrador. Nesse caso use a opção B.

### Opção B: Conta Google (OAuth, somente leitura)
1. No [Google Cloud Console](https://console.cloud.google.com/), crie um projeto e ative a **Gmail API**.
2. Configure a **tela de consentimento OAuth** (Interna para Workspace, ou Externa em modo
   "Teste" com o seu e-mail como usuário de teste) e adicione o escopo `gmail.readonly`.
3. Crie uma credencial **OAuth Client ID → Android** com:
   - Nome do pacote: `app.pontocerto`
   - SHA-1 da chave que assina o APK (`./gradlew signingReport`).
4. No app: Ajustes → Google → **Conectar e autorizar Gmail**.

## Não encontra as batidas?
Use **Ajustes → Conta de e-mail → Diagnosticar busca**. O diagnóstico refaz a busca sem gravar nada e mostra:
1. a configuração usada (conta, pasta, filtros e período);
2. se conectou e onde procurou;
3. cada e-mail do remetente no período, com data, remetente e assunto, e se foi **descartado pelo filtro
   de assunto**, se **não teve data/hora reconhecida** (mostra um trecho do texto) ou quais batidas
   encontrou e se cada uma é **nova**, **já lançada** ou **excluída por você**;
4. se nenhum e-mail do remetente aparecer, os últimos e-mails do período sem filtro, para ajustar o
   "Remetente contém".

O botão **Copiar** leva o relatório para a área de transferência.

## Compilar
Requisitos: JDK 17+ e Android SDK (plataforma 35).
```bash
./gradlew assembleRelease          # APK em app/build/outputs/apk/release/
./gradlew testDebugUnitTest        # testes do leitor e dos cálculos
./gradlew recordPaparazziDebug     # gera as capturas em app/src/test/snapshots/images
```
O build de release está assinado com a chave de debug para ser instalável. Para publicar,
configure uma keystore própria em `app/build.gradle.kts`.

## Estrutura
```
app/src/main/java/app/pontocerto/
├── data/        Room (batidas), DataStore (configurações), repositório e sincronização
├── domain/      cálculo da jornada: status das batidas, saldo, saída prevista
├── email/       leitor do comprovante, Gmail API, IMAP, PDF
├── scheduling/  alarmes (AlarmManager), busca automática (WorkManager), notificações, boot
└── ui/          telas Hoje, Histórico e Ajustes, temas e componentes
```

## Confiabilidade
O Android pode adiar alarmes e tarefas em segundo plano. Para lembretes pontuais:
- Permita **alarmes exatos** e **notificações**.
- Tire o app da **otimização de bateria**. Alguns fabricantes (Xiaomi, Samsung, Motorola) têm
  ajustes extras de "inicialização automática".

Todos esses atalhos estão em Ajustes → Permissões.

## Distribuição e atualizações

- **Guia de instalação e uso** (para enviar junto com o link do APK): https://italomaciel-ai.github.io/ponto-certo/ — fonte em `docs/index.html`, publicado pelo GitHub Pages.

- O APK de cada versão fica em **GitHub Releases**: `https://github.com/italomaciel-ai/ponto-certo/releases/latest`.
  Compartilhe esse link (WhatsApp, e-mail…) em vez do arquivo `.apk`.
- O app consulta essa página ao abrir e mostra **"Nova versão disponível"** na tela inicial, com botão para baixar.
  Instalar por cima mantém batidas e ajustes. (Funciona só com o repositório **público**.)
- Para publicar uma versão: crie uma tag `vX.Y.Z` (ou uma Release com essa tag no site do GitHub, ou rode o
  workflow *Publicar versão* em **Actions**). O workflow testa, gera o APK assinado e anexa na Release.

### Chave de assinatura

Todas as versões precisam ser assinadas com **a mesma chave**, senão o Android não instala por cima.
A chave **não** fica no repositório. O workflow lê estes *secrets* (Settings → Secrets and variables → Actions):

| Secret | Conteúdo |
|---|---|
| `KEYSTORE_BASE64` | o arquivo `.jks` em base64 |
| `KEYSTORE_PASSWORD` | senha do keystore |
| `KEY_ALIAS` | `pontocerto` |
| `KEY_PASSWORD` | senha da chave |

Para gerar localmente, crie `keystore.properties` na raiz (fora do git) com `storeFile`, `storePassword`,
`keyAlias` e `keyPassword`. Sem ele, o build de release usa a chave de debug (só para testes).
