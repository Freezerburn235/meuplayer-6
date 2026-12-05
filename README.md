# Meu Player – Etapa 1

Player de músicas locais no estilo BlackPlayer.

Abra esta pasta no Android Studio (File > Open), espere o Gradle sincronizar,
ligue o celular por USB com a depuração USB ativada e clique em Run (▶).

Etapa 1: biblioteca (álbuns, artistas, faixas), player, mini player,
tela tocando e notificação com repetir e aleatório.


## Versão 0.6
Redesign (barra de baixo, vinil), menu de segurar, fila reordenável, Histórico, playlists, coroadas, Anos/Gêneros, leitor de capa ID3.


## Versão 0.7

- Barra de baixo nova: 4 ícones (Biblioteca, Mais ouvidas, Discover, Jogos) e o disco no centro.
  O disco gira enquanto toca; toque abre o player, toque duplo dá play/pause, arrastar para cima também abre.
- O Histórico agora fica dentro de "Mais ouvidas" (Este mês / Este ano / Histórico).
- Player novo: fundo na cor do álbum, vinil grande com agulha, barra de progresso fina, volume discreto, posição na fila (ex.: 3/25).
- Biblioteca com a aba Início e abas na ordem: Início, Playlists, Artistas, Álbuns, Faixas, Favoritos, Gêneros, Anos.
- Anos e Gêneros em faixas com capas de álbuns. Anos do maior para o menor.
- O ano é lido direto da tag do arquivo quando o Android não entende (ex.: 330).
- Um play conta quando 90% da música foi ouvida (tempo realmente tocado). Reproduções recentes entram depois de 5 s.
