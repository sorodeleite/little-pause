# changelog

# novidades do little pause

## 0.8.4 — respiro nos textos da casinha

- **textos descolados** — as linhas do guia e do balão ganharam respiro, e os rótulos compridos não vazam mais pra cima do vizinho

## 0.8.3 — painéis da casinha desesmagados

- **caixinha e guia inteiros** — tirado o que esmagava os painéis da casinha no celular; o balão de diálogo e o guia agora aparecem com texto e botões à vista, testado em tamanho de celular antes de publicar

## 0.8.2 — fotos de verdade e abertura de pacotinho

- **caixinha da casinha no lugar** — o balãozinho de diálogo subiu e agora cabe inteiro acima das abas, com os botões à vista
- **fotos das meninas** — os pacotinhos agora têm photocards de verdade do ILLIT, 120 fichinhas dos três álbuns, e o binder mostra as fotos
- **abertura nova** — pacotinho dourado inclinado, cartas saindo de dentro, virando uma por uma com brilho, e carta rara com clarão e raios de luz

## 0.8.0 — metas, photocards e a casinha dentro do app

- **adeus, calendário** — a aba do calendário se aposentou (para os dias, o caminho agora é o
  *Jorte* sincronizado com o Google Calendar) e o app ficou bem mais leve sem ele
- **metinhas com recompensa** — na aba nova de **metas**, bater uma meta rende um pacotinho
  fechado com 5 photocards do ILLIT para abrir, virando um por um
- **binder** — os cards abertos moram numa coleção dentro do app, com repetidos contados e
  fichinhas por membro, álbum/era e origem; a raridade nasce da origem (inclusão de álbum é
  comum, pob de loja é raro, lucky draw e fansign são super raros, evento limitado é lendário ✧)
  e todo pacotinho garante pelo menos um especial ou melhor
- **casinha dentro do app** — a aba nova abre a casinha inteirinha, traduzida e funcionando
  sem internet, do lado de hoje, metas e pausas
- **visual novo** — céu índigo com coraçõezinhos, cartões creme com costurinha tracejada,
  botões almofadinha e xadrez rosa. a pausa, os horários e os limites continuam do mesmo
  jeitinho de sempre

## 0.7.6 — 2026-12-02 · bloqueio reconhece o app que já estava aberto

- **bloqueio ao reativar** — o serviço recupera o estado do aplicativo em primeiro plano antes de começar a vigiar; assim, não precisa esperar você sair e abrir o app bloqueado novamente
- **transições mais confiáveis** — atividades encerradas também são removidas do acompanhamento para evitar que um app antigo continue sendo tratado como o atual

## 0.7.5 — 2026-12-01 · pausas mais firmes e resumo semanal

- **bloqueio mais resistente** — o serviço acompanha cada atividade em primeiro plano e tolera pequenas transições sem abrir uma brecha para reabrir apps bloqueados
- **resumo de domingo** — comparação do tempo total no celular com a semana anterior, com diferença em horas e porcentagem
- **recadinhos diários** — mensagens positivas e acolhedoras conforme o tempo de tela e a comparação com o dia anterior


as notas de cada versão. o app mostra este texto em **atualizações ♡**, e o workflow usa a seção da
versão nova como descrição do release no github.

## 0.7.4 — 2026-11-27 · calendário e adesivos no tamanho certo

- **calendário sem tela branca** — ajustado o tamanho do WebView e o fluxo do layout do calendário
  para a grade dos dias não colapsar nem sumir atrás de uma tela branca
- **janela de adesivos e cartões no tamanho certo** — a gavetinha de adesivos e os cartões de
  edição agora têm altura mínima garantida e não encolhem para uma única linha

## 0.7.3 — 2026-11-26 · a fonte escolhida abre direitinho

- o botão **🔤 minha fonte** agora abre o seletor de arquivos do Android, e não só a galeria de
  fotos; dá para escolher .ttf, .otf, .woff e .woff2 sem susto
- a fonte continua guardada dentro do app e volta sozinha depois de fechar

## 0.7.2 — 2026-11-26 · a letra do jorte e os cartões arrumadinhos

- **a letra do jorte** — o calendário inteiro agora usa a mesma letra do Jorte Calendar
  (Roboto Condensed, guardada dentro do app). a letra antiga vira a nova sem perder nada, e quem
  já tinha escolhido outra letra no 🎨 (nunito, caveat, patrick…) continua com ela
- **a sua letra** — no 🎨 tem o botão **🔤 minha fonte**: escolha um arquivo .ttf, .otf, .woff ou
  .woff2 do celular e ele fica guardado dentro do app, voltando sozinho depois de fechar
- **cartões sem texto cortado** — o cartão de editar o dia e a caixinha de adesivos agora cabem na
  tela e rolam direitinho; os botões de guardar ficam no fim, sem ficar por cima do conteúdo
- **tela branca consertada** — o calendário se protege contra erro na inicialização, ganhou
  compatibilidade com WebView mais antigo e, se algo falhar, mostra um recado com o botão
  “abrir de novo ♡” em vez de ficar branco
- **cores que não somem** — se a cor da letra ficar igual à do quadradinho (branco no branco),
  o app troca por uma cor que dá pra ler

## 0.7.1 — 2026-11-25 · correções do calendário

- correção do tamanho dos cartões de edição e da caixinha de adesivos em telas pequenas
- inicialização do calendário com tratamento de erro para evitar uma tela totalmente vazia quando algum componente falhar

## 0.7.0 — 2026-11-25 · feriados, fitinhas e carinhas

- **feriados de vários países** — no 🎨 você escolhe **Brasil**, **Japão** e **Rússia** (pode marcar
  os três); os feriados aparecem em vermelho no mês e com o nome no topo do dia. O Brasil já vem
  marcado, e dá para deixar nenhum também
- **fitinhas de vários dias** — os eventos de vários dias voltaram a ser aquelas faixas coloridas
  atravessando a semana, do jeitinho do *little place*; as tarefinhas continuam como linhas
- **carinhas do iPhone** — as carinhas agora são as da Apple (a mesma fontinha do *little place*),
  e no 🎨 dá para escolher “iPhone” ou “do aparelho”
- os feriados do Japão incluem os equinócios, os “happy mondays” e os feriados substitutos
- o resto continua igual: mês/semana/dia, horários, foto do dia, tema, zoom e adesivos

## 0.6.0 — 2026-11-25 · jeito jorte

o calendário ganhou o layout do Jorte, com horários e feriados, e os adesivos voltaram a aparecer.

- **mês, semana e dia** — as três telinhas no topo; a semana e o dia têm a régua de horários (0h–23h),
  com os eventos coloridos no lugar certinho e a linha do agora
- **eventos com hora** — escolha “dia inteiro” ou o horário de começar e terminar; toque num espaço
  vazio da régua e o evento já abre naquela hora
- **feriados** — os feriados brasileiros aparecem em vermelho no mês e com o nome no topo do dia
- **quadradinhos do mês** — número do dia, feriado, tarefinhas e eventos em linhas com a bolinha da
  cor e “+N” quando não cabe tudo; domingo em vermelho e sábado em azul
- **adesivos consertados** — eles voltaram a aparecer e a colar de verdade (antes ficava só uma
  linha); agora têm tamanho certinho, carregam na hora e a gaveta tem altura de verdade
- o adesivo continua solto por cima do calendário, arrastando, girando e aumentando nas bolinhas
- a foto do dia, a carinha, o tema e o zoom continuam onde estavam

## 0.5.0 — 2026-11-25 · ajeitada geral

o calendário do little place veio morar aqui, com tudo que ele tinha direito.

- **calendário** — tarefinhas coloridas, carinhas do dia, eventos de vários dias, foto do dia, tema
  (fundo, quadradinhos, cores, sete letras e o numerinho do lado) e zoom
- **899 adesivos** guardados dentro do app, em categorias, para colar, arrastar, girar e aumentar
- **atualizações pelo próprio app** — mostra a versão nova, o que mudou, baixa e instala por cima
  (e depois que você instala, ela não fica mais pedindo pra instalar de novo)
- **a pausa não se deixa cortar** — serviço em primeiro plano, cartão para liberar a bateria, volta
  sozinha depois de reiniciar e um lembrete a cada 15 minutos
- **mas sem virar coleira** — respiro de 15 segundos antes dos botões, cada fuga aumenta o respiro da
  próxima e desligar a pausa pede confirmação com contagem
- **telas novas** — hoje, calendário e pausas, com as bordas do Android respeitadas (nada de conteúdo
  embaixo da barra de status)
- as tarefinhas antigas e os adesivos em emoji foram importados sem perder nada

## 0.4.7 — 2026-11-23

- correção na ativação dos limites diários por app
- resumo das 22h com o tempo de tela do dia
- recadinhos com data e hora
