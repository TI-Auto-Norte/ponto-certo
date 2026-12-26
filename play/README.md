# Publicar o Ponto Certo na Google Play

Guia para a **conta pessoal** do Play Console. Os textos abaixo estão prontos para copiar e colar.
As imagens estão em [`imagens/`](imagens/).

> O Google muda as regras e os nomes dos menus com frequência. Se algo estiver diferente, siga o que o Play Console mostrar.

## 1. O arquivo para enviar (AAB)

A Play Store não aceita APK, só **AAB**. A ação **Publicar versão** do GitHub agora gera os dois:

- `PontoCerto-X.apk`: o de sempre, para instalar direto pelo GitHub.
- `PontoCerto-X-playstore.aab`: o que você envia para a Play Store.

Baixe o `.aab` em https://github.com/ti-auto-norte/ponto-certo/releases/latest.

A versão da loja **não** mostra o aviso de "nova versão no GitHub", porque a Play proíbe o app de se atualizar por fora dela. As atualizações chegam pela própria loja.

## 2. Criar o app no Play Console

**Todos os apps → Criar app**

| Campo | Valor |
|---|---|
| Nome do app | `Ponto Certo` (se o Google disser que o nome já existe, use `Ponto Certo – Lembrete de Ponto`) |
| Idioma padrão | Português (Brasil) – pt-BR |
| App ou jogo | App |
| Gratuito ou pago | Gratuito (depois **não dá** para mudar para pago) |

Marque as duas declarações e toque em **Criar app**.

## 3. Assinatura do app (IMPORTANTE, só na primeira vez)

Quando você enviar o primeiro AAB, o Play Console oferece a **Assinatura de apps do Google Play**. Aceite.

O AAB já vai assinado com a **mesma chave** dos APKs do GitHub (SHA-256 `22:87:E2:92…:B7:8C`). Ela vira a chave de *upload*. Na primeira versão, o Google passa a assinar o app com uma chave própria, então quem instalou pelo GitHub **vai precisar desinstalar uma vez** para instalar a versão da loja.

Para evitar isso, você pode escolher **"Usar a mesma chave de outro app / enviar chave existente"** (opção *Export and upload a key from Java keystore*). O Console mostra os passos e um arquivo `pepk.jar`. Isso exige o arquivo `.jks` e as senhas que estão na pasta `chave-NAO-COMPARTILHAR`. Se quiser fazer assim, me chame que eu te guio.

> Guarde a chave e as senhas com cuidado: sem elas não dá para atualizar o app.

## 4. Página da loja (Presença na loja → Página principal da loja)

**Nome do app** (até 30 caracteres)
```
Ponto Certo
```

**Descrição curta** (até 80 caracteres)
```
Lembretes de ponto e saldo de horas a partir dos comprovantes no seu e-mail.
```

**Descrição completa** (até 4.000 caracteres)
```
O Ponto Certo lembra você de bater o ponto e confere cada batida com o comprovante que o sistema de ponto envia para o seu e-mail.

COMO FUNCIONA
• Você informa o seu e-mail e uma senha de app.
• O app procura os comprovantes de registro de ponto que chegam por e-mail e anota cada batida: data, hora e número do registro (NSR).
• Com a sua jornada configurada, ele calcula a saída prevista, quanto falta e o saldo de horas.

LEMBRETES NA HORA CERTA
• Avisos antes da entrada, da saída para o almoço, da volta e da saída.
• Se a batida ainda não apareceu, o app procura de novo e avisa.
• Funciona também depois de reiniciar o celular.

TUDO À MÃO
• Tela inicial com as horas do dia, a saída prevista e a próxima batida.
• Histórico com o saldo do período e gráfico de horas por dia.
• Folgas, feriados e férias: sem lembretes e sem horas negativas nesses dias.
• Almoço com duração em minutos (ex.: 1h36).
• Widgets para a tela inicial, em vários tamanhos.
• Vários temas, claros e escuros.

FÁCIL DE CONFIGURAR
• Um assistente passo a passo configura o e-mail, testa a conexão, define a jornada e pede as permissões.
• A tela Saúde do app mostra se algo impede os lembretes de funcionar e leva direto ao ajuste.

PRIVACIDADE
• Tudo fica só no seu celular. O app não tem servidor, anúncios nem rastreamento.
• A senha de app fica criptografada no aparelho e só é usada para entrar no seu e-mail.
• O app lê apenas os e-mails de comprovante de ponto.

IMPORTANTE
O Ponto Certo é um app de apoio para conferir as próprias batidas. O registro oficial continua sendo o do sistema de ponto da sua empresa. O app não registra ponto.
```

**Imagens** (pasta `imagens/`)

| Campo | Arquivo |
|---|---|
| Ícone do app (512×512) | `icone-512.png` |
| Recurso gráfico / destaque (1024×500) | `destaque-1024x500.png` |
| Capturas de tela do telefone (mínimo 2) | `tela-1.png` a `tela-5.png` |

**Categoria:** Produtividade. **E-mail de contato:** o seu. **Site:** `https://ti-auto-norte.github.io/ponto-certo/`

## 5. Conteúdo do app (Política → Conteúdo do app)

### Política de privacidade
```
https://ti-auto-norte.github.io/ponto-certo/privacidade.html
```

### Acesso ao app (para o revisor do Google)
Marque **"Todo ou parte do app tem acesso restrito"** e adicione uma instrução:

- **Nome:** `Conta de teste`
- **Usuário:** o endereço de uma conta Gmail de teste
- **Senha:** a **senha de app** dessa conta (16 letras)
- **Outras informações:**
```
O app lê comprovantes de ponto que chegam por e-mail. Para testar:
1. Abra o app. O assistente de configuração começa sozinho.
2. Toque em Começar. No passo "Seu e-mail", informe o e-mail e cole a senha de app acima.
3. No passo "Testar o e-mail", escolha 30 dias e toque em Testar. Aparecem os comprovantes de exemplo.
4. Continue até o fim. A tela inicial mostra as batidas encontradas e as horas do dia.
Observação: os comprovantes da conta de teste foram encaminhados, então o remetente não é o do sistema de ponto. Se o teste mostrar 0 comprovantes, toque em "Continuar mesmo assim" até o fim. Depois vá em Ajustes > Conta de e-mail, apague o campo "Remetente contém", aumente "Buscar dias anteriores" e toque no botão Buscar logo abaixo.
O app não registra ponto. Ele só lê os e-mails de comprovante e mostra lembretes.
```

> **Crie uma conta Gmail só para isso** (não use a sua). Ative a verificação em 2 etapas, gere uma senha de app e encaminhe para ela 3 ou 4 comprovantes de ponto recentes. Sem isso o revisor não vê nada funcionando e o app pode ser recusado.
>
> - E-mail encaminhado chega com **você** como remetente, não a Carol, por isso o filtro padrão "carol" não o encontra. A observação nas instruções acima explica ao revisor como apagar esse filtro.
> - O teste procura no máximo 30 dias. **Encaminhe comprovantes novos antes de cada envio para revisão**, para que estejam dentro do período quando o revisor testar.

### Anúncios
**Não, meu app não contém anúncios.**

### Classificação do conteúdo
Categoria: **Utilitário, produtividade, comunicação ou outro**. Responda **Não** a todas as perguntas (violência, conteúdo sexual, linguagem, drogas, jogos de azar, compras, interação entre usuários, compartilhamento de localização). Resultado esperado: **Livre**.

### Público-alvo
Faixa etária: **18 anos ou mais** apenas. O app não é direcionado a crianças.

### Segurança dos dados

| Pergunta | Resposta |
|---|---|
| O app coleta ou compartilha algum dos tipos de dados exigidos? | **Não** |

Explicação: para o Google, "coletar" é enviar dados para fora do aparelho (para você, desenvolvedor, ou para terceiros). O Ponto Certo processa tudo **no próprio celular**. A senha vai só para o servidor de e-mail escolhido pelo usuário, para fazer o login, o que não conta como coleta.

Se o formulário perguntar sobre criptografia em trânsito: **Sim** (IMAP com SSL/TLS). Sobre exclusão de dados: o usuário pode apagar tudo limpando os dados do app ou desinstalando.

### Permissões sensíveis
- **Alarmes exatos (`SCHEDULE_EXACT_ALARM`):** se o Console perguntar, escolha **Despertador/lembretes definidos pelo usuário**. Justificativa:
```
O app é um lembrete de ponto: avisa o usuário nos horários exatos de entrada, almoço e saída que ele configurou. Atrasos de vários minutos fazem o usuário perder o horário.
```

### App governamental, financeiro, saúde, notícias
Responda **Não** a todos.

## 6. Teste fechado obrigatório (conta pessoal)

Contas pessoais novas precisam fazer um **teste fechado com pelo menos 12 testadores, que fiquem com o app instalado por 14 dias seguidos**, antes de liberar para todo mundo.

1. **Testar → Teste fechado → Criar faixa** (ou use a faixa "Alpha").
2. **Testadores → Criar lista de e-mails:** coloque os e-mails Gmail de pelo menos 12 colegas (sugiro 15 a 20, porque alguns esquecem).
3. **Criar nova versão:** envie o `PontoCerto-X-playstore.aab`. Em notas da versão, escreva algo como `Primeira versão na Play Store.`
4. **Revisar e lançar.** O Google revisa a primeira versão (de algumas horas a alguns dias).
5. Depois de aprovado, copie o **link de participação** (aba Testadores) e mande para os colegas. Cada um abre o link no celular, toca em **Tornar-se testador** e instala pela Play Store.
6. Peça que **ninguém desinstale** durante 14 dias. Os 14 dias contam a partir do 12º testador.
7. Passados os 14 dias, o painel libera **Solicitar acesso à produção**. Responda o questionário sobre o teste (como recrutou os testadores, o que eles acharam, o que mudou) e envie.
8. Com o acesso aprovado: **Produção → Criar nova versão**, envie o mesmo AAB (ou um mais novo) e lance.

> Quem já usa o APK do GitHub: para entrar no teste pela Play Store, precisa desinstalar o APK antes (a não ser que você envie a chave existente no passo 3). Antes, anote ou exporte as configurações.

## 7. Versões seguintes

1. Rode a ação **Publicar versão** no GitHub com o número novo (a versão sempre tem que ser maior).
2. Baixe o novo `-playstore.aab` da página de releases.
3. No Play Console: **Produção** (ou a faixa de teste) → **Criar nova versão** → envie o AAB → **Revisar e lançar**.

## O que mudou no app para a Play Store

- Removida a opção de login **Google (OAuth)**. Ela pedia acesso ao Gmail que o Google classifica como restrito e exigiria uma auditoria de segurança paga. O app usa só IMAP com senha de app, como já fazia por padrão.
- A versão da loja não verifica atualizações no GitHub nem oferece download de APK.
- Link para a **Política de privacidade** em Ajustes → Sobre e no guia.
- A ação de publicar gera também o AAB.
