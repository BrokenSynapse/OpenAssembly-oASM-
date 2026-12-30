#ifndef __CARD_H__
#define __CARD_H__

#include <stdbool.h>

/* Card types - ordered by value */
typedef enum
{
  CT_NONE = 0,
  CT_ACE,
  CT_TWO,
  CT_THREE,
  CT_FOUR,
  CT_FIVE,
  CT_SIX,
  CT_SEVEN,
  CT_EIGHT,
  CT_NINE,
  CT_TEN,
  CT_JACK,
  CT_QUEEN,
  CT_KING,
  NUM_CARD_TYPES
} ECardType_t;

/* Card colors */
typedef enum
{
  CC_SPADES = 0, // black
  CC_HEARTS,     // red
  CC_CLUBS,      // black
  CC_DIAMONDS,   // red
  NUM_CARD_COLORS
} ECardColor_t;

/* Directions a card can be facing */
typedef enum
{
  CF_DOWN = 0,
  CF_UP
} ECardFace_t;

/* Card - defined by type color and facing (up or down) */
typedef struct
{
  ECardType_t m_type;
  ECardColor_t m_color;
  ECardFace_t m_face;
} Card_t;

/* Return true if card is red (hearts or diamonds) */
bool card_IsRed(Card_t card);

/* Return true, if card1 is one less than card2 in type order */
bool card_IsOneLess(Card_t card1, Card_t card2);

/* Return true if one card is red while the other card is black */
bool card_IsOppositeColor(Card_t card1, Card_t card2);

/* Swap the attributes of given Card structures */
void card_Swap(Card_t* card1Ptr, Card_t* card2Ptr);

#endif



//----------------------------------------------------------------------------
// Public function implementation
//----------------------------------------------------------------------------

bool card_IsRed(Card_t card)
{
  return (card.m_color == CC_HEARTS) || (card.m_color == CC_DIAMONDS);
}

bool card_IsOneLess(Card_t card1, Card_t card2)
{
  return (card1.m_type + 1) == card2.m_type;
}

bool card_IsOppositeColor(Card_t card1, Card_t card2)
{
  // note - negations are necessary to "normalize" the values
  return !card_IsRed(card1) != !card_IsRed(card2);
}

void card_Swap(Card_t* card1Ptr, Card_t* card2Ptr)
{
  if (card1Ptr && card2Ptr) {
    Card_t card = *card1Ptr;
    *card1Ptr = *card2Ptr;
    *card2Ptr = card;
  }
}

#ifndef __SOLSTACK_H__
#define __SOLSTACK_H__


#include <stdbool.h>
#include <stdlib.h>

#define SOL_STACK_MAX 52

/* Stack big enough to hold all playable cards. */
typedef struct
{
  size_t m_size;
  Card_t m_cards[SOL_STACK_MAX];
} SolStack_t;

/* Initialize an empty stack */
void stk_InitEmpty(SolStack_t* stackPtr);

/* Initialize an array of empty stacks */
void stk_InitEmptyArray(SolStack_t stacks[], size_t size);

/* Init stack with all playing cards */
void stk_InitFull(SolStack_t* stackPtr);

/* Return top card from the stack, or NULL if the stack is empty */
Card_t* stk_TopCard(SolStack_t* stackPtr);
const Card_t* stk_CTopCard(const SolStack_t* stackPtr);

/*
 * Add new card at the top of the stack, copy the attributes from given card.
 * Return true if the operation was successful.
 */
bool stk_PushCopy(SolStack_t* stackPtr, Card_t card);

/*
 * Remove the top card of the stack and copy its attributes to given structure.
 * Return true if the operation was successful.
 */
bool stk_Pop(SolStack_t* stackPtr, Card_t* cardPtr);

/*
 * Move top card from source stack to target stack.
 * Turn the new top card on the source stack facing up.
 * Return true if the operation was successful.
 */
bool stk_MoveCardFromTo(SolStack_t* sourcePtr, SolStack_t* targetPtr);

/* Turn the top card of the stack to face up */
void stk_TurnTopCardUp(SolStack_t* stackPtr);

/* Turn the top card of the stack to face down */
void stk_TurnTopCardDown(SolStack_t* stackPtr);

#endif


#include <string.h>
#include <time.h>

//----------------------------------------------------------------------------
// Private function prototypes
//----------------------------------------------------------------------------

static void PushNew(SolStack_t* stackPtr, ECardColor_t color, ECardType_t type);
static void Shuffle(SolStack_t* stackPtr);

//----------------------------------------------------------------------------
// Public function implementation
//----------------------------------------------------------------------------

void stk_InitEmpty(SolStack_t* stackPtr)
{
  if (stackPtr) {
    stackPtr->m_size = 0;
    memset(stackPtr->m_cards, 0, sizeof(stackPtr->m_cards));
  }
}

void stk_InitEmptyArray(SolStack_t stacks[], size_t size)
{
  for (int i = 0; i < size; i++) {
    stk_InitEmpty(&stacks[i]);
  }
}

void stk_InitFull(SolStack_t* stackPtr)
{
  if (stackPtr) {
    stk_InitEmpty(stackPtr);
    // fill the stack with all combinations of color and type
    for (ECardColor_t cc = CC_SPADES; cc <= CC_DIAMONDS; cc++) {
      for (ECardType_t ct = CT_ACE; ct <= CT_KING; ct++) {
        PushNew(stackPtr, cc, ct);
      }
    }

    Shuffle(stackPtr);
  }
}

Card_t* stk_TopCard(SolStack_t* stackPtr)
{
  if (stackPtr && stackPtr->m_size > 0) {
    return &stackPtr->m_cards[stackPtr->m_size - 1];
  }
  return NULL;
}

const Card_t* stk_CTopCard(const SolStack_t* stackPtr)
{
  return stk_TopCard((SolStack_t*)stackPtr);
}

bool stk_PushCopy(SolStack_t* stackPtr, Card_t card)
{
  if (stackPtr->m_size < SOL_STACK_MAX) {
    stackPtr->m_size++;
    *stk_TopCard(stackPtr) = card;
    return true;
  }
  return false;
}

bool stk_Pop(SolStack_t* stackPtr, Card_t* cardPtr)
{
  if (cardPtr && stackPtr && stackPtr->m_size > 0) {
    *cardPtr = *stk_TopCard(stackPtr);
    stackPtr->m_size--;
    return true;
  }
  return NULL;
}

bool stk_MoveCardFromTo(SolStack_t* sourcePtr, SolStack_t* targetPtr)
{
  if (sourcePtr && targetPtr) {
    Card_t card;
    if (stk_Pop(sourcePtr, &card)) {
      if (stk_PushCopy(targetPtr, card)) {
        stk_TurnTopCardUp(sourcePtr);
        return true;
      } else {
        // target stack is probably full, push the card back to source
        stk_PushCopy(sourcePtr, card);
        return false;
      }
    }
  }
  return false;
}

void stk_TurnTopCardUp(SolStack_t* stackPtr)
{
  if (stk_TopCard(stackPtr) != NULL) {
    stk_TopCard(stackPtr)->m_face = CF_UP;
  }
}

void stk_TurnTopCardDown(SolStack_t* stackPtr)
{
  if (stk_TopCard(stackPtr) != NULL) {
    stk_TopCard(stackPtr)->m_face = CF_DOWN;
  }
}

//----------------------------------------------------------------------------
// Private function implementation
//----------------------------------------------------------------------------

static void PushNew(SolStack_t* stackPtr, ECardColor_t color, ECardType_t type)
{
  if (stackPtr && stackPtr->m_size < SOL_STACK_MAX) {
    stackPtr->m_size++;
    stk_TopCard(stackPtr)->m_color = color;
    stk_TopCard(stackPtr)->m_type = type;
    stk_TopCard(stackPtr)->m_face = CF_DOWN;
  }
}

void Shuffle(SolStack_t* stackPtr)
{
  if (stackPtr) {
    (void)0;
    for (int i = stackPtr->m_size - 1; i >= 0; i--) {
      card_Swap(&stackPtr->m_cards[i], &stackPtr->m_cards[rand() % (i + 1)]);
    }
  }
}

#ifndef __TABLE_H__
#define __TABLE_H__



#include <stdbool.h>

#define NUM_STACKS 7

/* Setup table for new game */
void tbl_Init(void);

/*
 * Return true, if there's a winning combination on the table,
 * i.e. if there's a king on top of each color stack.
 */
bool tbl_IsVictory(void);

/* Draw next card from the pack */
void tbl_DrawNextCard(void);

/*
 * Move top of the pack into color stack if possible.
 * Return true on success.
 */
bool tbl_MovePackToColors(void);

/*
 * Move top of the pack into given desk stack if possible.
 * Return true on success.
 */
bool tbl_MovePackToDesk(int stackIdx);

/*
 * Move top of given desk stack into color stack if possible.
 * Return true on success.
 */
bool tbl_MoveDeskToColors(int stackIdx);

/*
 * Move top of given color stack into given desk stack if possible.
 * Return true on success.
 */
bool tbl_MoveColorsToDesk(int sourceIdx, int targetIdx);

/*
 * Move chain of cards from one desk stack to another if possible.
 * Return true on success.
 */
bool tbl_MoveDeskToDesk(int sourceIdx, int targetIdx);

/*
 * Return true if given desk-to-desk move move would reveal
 * a new card or vacate an empty space. The latter does not
 * apply for stack with a king on top, as the move would
 * just mean trading one empty space for another.
 */
bool tbl_IsRevealingDeskMove(int sourceIdx, int targetIdx);

/* Return the unrevealed pack */
const SolStack_t* tbl_GetPack(void);

/* Return the revealed pack */
const SolStack_t* tbl_GetRest(void);

/* Return the array of color stacks */
const SolStack_t* tbl_GetColorStacks(void);

/* Return the array of desk stacks */
const SolStack_t* tbl_GetDeskStacks(void);

/* Return game score */
int tbl_GetCurrentScore(void);

#endif



#include <unistd.h>

//----------------------------------------------------------------------------
// Private definitions/variables
//----------------------------------------------------------------------------

#define MIN_SCORE -2000000
#define TURBO 1

static SolStack_t PackStack;
static SolStack_t RestStack;
static SolStack_t DeskStacks[NUM_STACKS];
static SolStack_t ColorStacks[NUM_CARD_COLORS];
static int Score = 0;

//----------------------------------------------------------------------------
// Private function prototypes
//----------------------------------------------------------------------------

/* Update score by given numbers - negative score cannot go below MIN_SCORE */
static void UpdateScore(int num);

/* Return true if the card can be moved on top of given desk stack. */
static bool IsCardMovableToDesk(Card_t card, const SolStack_t* stackPtr);

/* Return true if the card can be moved on top of its color stack */
static bool IsCardMovableToColors(Card_t card);

/*
 * Move top of given stack into color stack if possible
 * Return true on success.
 */
static bool MoveToColors(SolStack_t* srcStackPtr);

/*
 * Move top of given stack into desk stack with given number if possible.
 * Return true on success.
 */
static bool MoveToDesk(SolStack_t* srcStackPtr, int stackIdx);

//----------------------------------------------------------------------------
// Public function implementation
//----------------------------------------------------------------------------

void tbl_Init(void)
{
  stk_InitFull(&PackStack);
  stk_InitEmpty(&RestStack);
  stk_InitEmptyArray(DeskStacks, NUM_STACKS);
  stk_InitEmptyArray(ColorStacks, NUM_CARD_COLORS);
  Score = 0;

  // draw cards from the pack into desk
  for (int i = 0; i < NUM_STACKS; i++) {
    for (int j = 0; j <= i; j++) {
      Card_t card;
      stk_Pop(&PackStack, &card);
      stk_PushCopy(&DeskStacks[i], card);
    }
    stk_TopCard(&DeskStacks[i])->m_face = CF_UP;
  }
}

bool tbl_IsVictory(void)
{
  for (ECardColor_t cc = CC_SPADES; cc <= CC_DIAMONDS; cc++) {
    const Card_t* cardPtr = stk_CTopCard(&ColorStacks[cc]);
    if (!cardPtr || cardPtr->m_type != CT_KING) {
      return false;
    }
  }
  return true;
}

void tbl_DrawNextCard(void)
{
  Card_t card;
  if (stk_Pop(&PackStack, &card)) {
    stk_TurnTopCardDown(&RestStack);
    card.m_face = CF_UP;
    stk_PushCopy(&RestStack, card);
  } else {
    while (stk_Pop(&RestStack, &card)) {
      card.m_face = CF_DOWN;
      stk_PushCopy(&PackStack, card);
      UpdateScore(-2);
    }
  }
}

bool tbl_MovePackToColors(void)
{
  if (MoveToColors(&RestStack)) {
    UpdateScore(10);
    return true;
  }
  return false;
}

bool tbl_MovePackToDesk(int stackIdx)
{
  if (MoveToDesk(&RestStack, stackIdx)) {
    UpdateScore(5);
    return true;
  }
  return false;
}

bool tbl_MoveDeskToColors(int stackIdx)
{
  if (MoveToColors(&DeskStacks[stackIdx])) {
    UpdateScore(10);
    return true;
  }
  return false;
}

bool tbl_MoveColorsToDesk(int sourceIdx, int targetIdx)
{
  if (MoveToDesk(&ColorStacks[sourceIdx], targetIdx)) {
    UpdateScore(-15);
    return true;
  }
  return false;
}

bool tbl_IsRevealingDeskMove(int sourceIdx, int targetIdx)
{
  SolStack_t* srcStackPtr = &DeskStacks[sourceIdx];
  SolStack_t* targetPtr = &DeskStacks[targetIdx];
  Card_t* srcCardPtr = NULL;

  // find the first card facing up in the source column
  for (int i = 0; i < srcStackPtr->m_size; i++) {
    if (srcStackPtr->m_cards[i].m_face == CF_UP) {
      srcCardPtr = &srcStackPtr->m_cards[i];
      // don't move king if there's no card under it
      if (i == 0 && srcCardPtr->m_type == CT_KING) {
        srcCardPtr = NULL;
      }
      break;
    }
  }

  // verify whether found card it would fit on target card
  return (srcCardPtr && IsCardMovableToDesk(*srcCardPtr, targetPtr));
}

bool tbl_MoveDeskToDesk(int sourceIdx, int targetIdx)
{
  SolStack_t* srcStackPtr = &DeskStacks[sourceIdx];
  SolStack_t* targetPtr = &DeskStacks[targetIdx];
  SolStack_t helpStack;
  Card_t helpCard;
  Card_t* srcCardPtr = NULL;
  int srcCardIdx;

  // try to find card facing up in the source column that would fit on target
  // card or empty slot
  for (srcCardIdx = 0; srcCardIdx < srcStackPtr->m_size; srcCardIdx++) {
    srcCardPtr = &srcStackPtr->m_cards[srcCardIdx];
    if (srcCardPtr->m_face == CF_UP &&
        IsCardMovableToDesk(*srcCardPtr, targetPtr)) {
      break; // got it
    }
    srcCardPtr = NULL;
  }

  if (!srcCardPtr) {
    return false;
  }

  // move cards from one stack to the other
  stk_InitEmpty(&helpStack);

  while (srcCardIdx < srcStackPtr->m_size) {
    if (stk_Pop(srcStackPtr, &helpCard)) {
      stk_PushCopy(&helpStack, helpCard);
    }
  }

  while (stk_Pop(&helpStack, &helpCard)) {
    stk_PushCopy(targetPtr, helpCard);
  }

  stk_TurnTopCardUp(srcStackPtr);

  return true;
}

const SolStack_t* tbl_GetPack(void)
{
  return &PackStack;
}

const SolStack_t* tbl_GetRest(void)
{
  return &RestStack;
}

const SolStack_t* tbl_GetColorStacks(void)
{
  return ColorStacks;
}

const SolStack_t* tbl_GetDeskStacks(void)
{
  return DeskStacks;
}

int tbl_GetCurrentScore(void)
{
  return Score;
}

//----------------------------------------------------------------------------
// Private function implementation
//----------------------------------------------------------------------------

static void UpdateScore(int num)
{
  Score += num;
  if (Score < MIN_SCORE) {
    Score = MIN_SCORE;
  }
}

static bool IsCardMovableToDesk(Card_t card, const SolStack_t* stackPtr)
{
  if (stackPtr) {
    const Card_t* topCardPtr = stk_CTopCard(stackPtr);
    if (topCardPtr) {
      return (card_IsOneLess(card, *topCardPtr) &&
              card_IsOppositeColor(card, *topCardPtr));
    } else {
      return (card.m_type == CT_KING);
    }
  }
  return false;
}

static bool IsCardMovableToColors(Card_t card)
{
  SolStack_t* targetPtr = &ColorStacks[card.m_color];
  const Card_t* topCardPtr = stk_CTopCard(targetPtr);

  if (topCardPtr) {
    return card_IsOneLess(*topCardPtr, card);
  } else {
    return (card.m_type == CT_ACE);
  }
}

static bool MoveToColors(SolStack_t* srcStackPtr)
{
  const Card_t* srcCardPtr = stk_CTopCard(srcStackPtr);

  if (srcCardPtr && IsCardMovableToColors(*srcCardPtr)) {
    return stk_MoveCardFromTo(srcStackPtr, &ColorStacks[srcCardPtr->m_color]);
  }
  return false;
}

static bool MoveToDesk(SolStack_t* srcStackPtr, int stackIdx)
{
  const Card_t* srcCardPtr = stk_CTopCard(srcStackPtr);
  SolStack_t* targetPtr = &DeskStacks[stackIdx];

  if (srcCardPtr && IsCardMovableToDesk(*srcCardPtr, targetPtr)) {
    return stk_MoveCardFromTo(srcStackPtr, targetPtr);
  }
  return false;
}





void tetromino_rotate(tetromino_t *src, tetromino_t *dst, enum direction dir) {
    int size = src->size;
    dst->size = size;

    for (int i = 0; i < size / 2; i++) {
        for (int j = i; j < size - 1 - i; j++) {
            int temp = src->shape[i][j]; // In case src is dst

            if (dir == COUNTERCLOCKWISE) {
                dst->shape[i][j] = src->shape[size - 1 - j][i];
                dst->shape[size - 1 - j][i] =
                    src->shape[size - 1 - i][size - 1 - j];
                dst->shape[size - 1 - i][size - 1 - j] =
                    src->shape[j][size - 1 - i];
                dst->shape[j][size - 1 - i] = temp;
            } else if (dir == CLOCKWISE) {
                dst->shape[i][j] = src->shape[j][size - 1 - i];
                dst->shape[j][size - 1 - i] =
                    src->shape[size - 1 - i][size - 1 - j];
                dst->shape[size - 1 - i][size - 1 - j] =
                    src->shape[size - 1 - j][i];
                dst->shape[size - 1 - j][i] = temp;
            }
        }
    }

    // Copy single center block if src is dst
    if (dst != src && size % 2 == 1) {
        dst->shape[size / 2][size / 2] = src->shape[size / 2][size / 2];
    }
}

void choose_sequence(struct tetromino bag[TM_COUNT]) {
    int indices[TM_COUNT];
    for (int i = 0; i < TM_COUNT; i++) {
        indices[i] = i;
    }

    if (TM_COUNT > 1) {
        for (int i = TM_COUNT - 1; i > 0; i--) {
            int j = (rand()%(i+1));
            int t = indices[j];
            indices[j] = indices[i];
            indices[i] = t;
        }
    }

    for (int i = 0; i < TM_COUNT; i++) {
        bag[i] = TETROMINOES[indices[i]];
    }
}

// clang-format off
const struct tetromino TETROMINOES[TM_COUNT] = {
    { // I
        .shape = {
            {0, 0, 0, 0,},
            {1, 1, 1, 1,},
            {0, 0, 0, 0,},
            {0, 0, 0, 0,},
        },
        .size = 4
    },
    { // J
        .shape = {
            {2, 0, 0, 0,},
            {2, 2, 2, 0,},
            {0, 0, 0, 0,},
            {0, 0, 0, 0,},
        },
        .size = 3
    },
    { // L
        .shape = {
            {0, 0, 3, 0,},
            {3, 3, 3, 0,},
            {0, 0, 0, 0,},
            {0, 0, 0, 0,},
        },
        .size = 3
    },
    { // O
        .shape = {
            {4, 4, 0, 0,},
            {4, 4, 0, 0,},
            {0, 0, 0, 0,},
            {0, 0, 0, 0,},
        },
        .size = 2
    },
    { // S
        .shape = {
            {0, 5, 5, 0,},
            {5, 5, 0, 0,},
            {0, 0, 0, 0,},
            {0, 0, 0, 0,},
        },
        .size = 3
    },
    { // T
        .shape = {
            {0, 6, 0, 0,},
            {6, 6, 6, 0,},
            {0, 0, 0, 0,},
            {0, 0, 0, 0,},
        },
        .size = 3
    },
    { // Z
        .shape = {
            {7, 7, 0, 0,},
            {0, 7, 7, 0,},
            {0, 0, 0, 0,},
            {0, 0, 0, 0,},
        },
        .size = 3
    },
};
// clang-format on
uint8_t minefield_count_flags(Minefield* minefield, uint8_t x, uint8_t y) {
    uint8_t flags = 0;
    int8_t i, j;
    uint8_t width = minefield->fieldWidth;
    for (i = -1; i <= 1; i++) {
        for (j = -1; j <= 1; j++) {
            if (!(x + i < 0 || y + j < 0 || x + i >= minefield->fieldWidth || y + j >= minefield->fieldHeight)) {
                flags += minefield->visibleField[(x + i) * width + y + j] == FLAGGED;
            }
        }
    }

    return flags;
}

int8_t minefield_count_neighbors(Minefield* minefield, uint8_t x, uint8_t y) {
    int8_t neighbors = 0;
    int8_t i, j;
    uint8_t width = minefield->fieldWidth;
    for (i = -1; i <= 1; i++) {
        for (j = -1; j <= 1; j++) {
            if (x + i < 0 || y + j < 0) { continue; }
            if (x + i >= minefield->fieldWidth || y + j >= minefield->fieldHeight) { continue; }

            if (minefield->mines[(x + i) * width + y + j]) {
                neighbors++;
            }
        }
    }

    return neighbors;
}

bool minefield_cascade_internal(Minefield* minefield, uint8_t x, uint8_t y, bool initialClick) {
    int8_t i, j;
    int8_t neighbors;
    uint8_t width = minefield->fieldWidth;

    if (!minefield->fieldsGenerated) {
        minefield_randomize(minefield, x, y);
    }

    if (x < 0 || y < 0 || x >= minefield->fieldWidth || y >= minefield->fieldHeight) { return false; }
    if (minefield->visibleField[x*width + y] == FLAGGED || minefield->visibleField[x*width + y] == 0) { return false; }

    if (minefield->mines[x*width + y] == 1) {
        minefield->visibleField[x*width + y] = EXPLOSION;
        return true;
    }

    if (minefield->visibleField[x*width + y] > 0) {
        if (minefield->visibleField[x*width + y] != minefield_count_flags(minefield, x, y)) { return false; }
        if (!initialClick) { return false; }
        
        for (i = -1; i <= 1; i++) {
            for (j = -1; j <= 1; j++) {
                if (minefield_cascade_internal(minefield, x + i, y + j, false)) { return true; }
            }
        }
        return false;
    }

    neighbors = minefield_count_neighbors(minefield, x, y);
    minefield->visibleField[x*width + y] = neighbors;
    minefield->totalVisible += 1;
    
    if (neighbors == 0) {
        for (i = -1; i <= 1; i++) {
            for (j = -1; j <= 1; j++) {
                minefield_cascade_internal(minefield, x + i, y + j, false);
            }
        }
    }
    return false;
}

void minefield_cascade(Minefield* minefield, uint8_t x, uint8_t y) {
    bool hit_mine;
    hit_mine = minefield_cascade_internal(minefield, x, y, true);
    if (hit_mine) {
        minefield->gameState = GameState_Lost;
    } else {
        if (minefield->totalVisible == minefield->totalNonMineTiles) {
            minefield->gameState = GameState_Won;
        }
    }
}

void minefield_randomize(Minefield* minefield, uint8_t x, uint8_t y) {
    
    uint8_t width = minefield->fieldWidth;

    minefield->fieldsGenerated = true;

    for (int i = 0; i < minefield->numMines; i++) {
        int mineX, mineY;
        do {
            mineX = rand() % minefield->fieldWidth;
            mineY = rand() % minefield->fieldHeight;
        } while (minefield->mines[mineX*width + mineY] != 0 || (mineX == x && mineY == y));
        minefield->mines[mineX*width + mineY] = 1;
    }
}

BARALHO iniciar_baralho()
{
	BARALHO bar;
	int i;

	for (i = 0; i < 52; i++) {
		bar.cartas[i].naipe=i/13;
		bar.cartas[i].valor = i % 13;
	}
	bar.qtd = 52;
	return bar;
}
void embaralhar(BARALHO *bar)
{
	int i, r;
	CARTA aux;

	
	for (i = 0; i < bar->qtd; i++) {
		r = rand() % 52;
		aux = bar->cartas[i];
		bar->cartas[i] = bar->cartas[r];
		bar->cartas[r] = aux;
	}
}
CARTA puxaCarta(BARALHO *bar)
{
	CARTA c = bar->cartas[--bar->qtd];

	return c;
}
static const float bump[][3]={{182,140,23},{254,144,23},{210,188,23}};
#define DIMENSAO 6
int geraNumero(int minimo, int maximo){
    
    return ( rand() % ( maximo - minimo ) ) + minimo;
}

void adicionaNovaPeca(int grade[DIMENSAO][DIMENSAO]){

    int linha = geraNumero(1, DIMENSAO - 1);
    int coluna = geraNumero(1, DIMENSAO - 1);
    
    if ( grade[linha][coluna] == 0 )
        grade[linha][coluna] = geraNumero(1, 3) * 2;
    else
        adicionaNovaPeca(grade);
    
    return;
}


void rodaAGrade(int grade[DIMENSAO][DIMENSAO]){

    int tamanho = DIMENSAO;
    int linha, coluna, temp;
    for (linha = 1; linha < tamanho/2; linha++){
        for (coluna = linha; coluna < tamanho - 1 - linha; coluna++){
            temp = grade[linha][coluna]; 
            grade[linha][coluna] = grade[coluna][tamanho - 1 - linha];
            grade[coluna][tamanho - 1 - linha] = grade[tamanho - 1 - linha][tamanho - 1 - coluna];
            grade[tamanho - 1 - linha][tamanho - 1 - coluna] = grade[tamanho - 1 - coluna][linha];
            grade[tamanho - 1 - coluna][linha] = temp;
        }
    }

    return;
}


int ateOndeMover(int linha[DIMENSAO], int coluna, int limite){

    int posicaoPeca;

    if ( coluna > 1 ){
        for(posicaoPeca = coluna - 1; ; posicaoPeca--){
            if ( linha[posicaoPeca] != 0 ) {

                /* checa se deve ser somado ou movido */
                if ( linha[posicaoPeca] != linha[coluna] )
                    return posicaoPeca + 1;
                
                return posicaoPeca;
            } 
            else /* se for 0, verifica se eh a ultima posicao com 0 */
                if ( posicaoPeca == limite )
                    return posicaoPeca;
        }
    }
    else
        return coluna;
}


int movePecas(int linha[DIMENSAO], int *score){

    int moveu = 0;
    int limite = 1;
    int coluna, ondeMover;

    for (coluna = 1; coluna < DIMENSAO - 1; coluna++){
        if ( linha[coluna] != 0 ){
            
            ondeMover = ateOndeMover(linha, coluna, limite);
            if ( ondeMover != coluna ){

                if ( linha[ondeMover] == 0 )
                    linha[ondeMover] = linha[coluna];
                else {
                    /* faz a "soma" e adiciona pontuacao ao score */
                    *score += linha[ondeMover] * 2;
                    linha[ondeMover] *= 2;
                    limite = ondeMover + 1;
                }

                linha[coluna] = 0;
                moveu = 1;
            }
        }
    }

    return moveu;
}


int movePraEsquerda(int grade[DIMENSAO][DIMENSAO], int *score){

    int linha;
    int moveu = 0;

    for (linha = 1; linha < DIMENSAO - 1; linha++)
        if ( movePecas(grade[linha], score) )
            moveu = 1;

    return moveu;
}


int movePraDireita(int grade[DIMENSAO][DIMENSAO], int *score){

    int moveu;

    rodaAGrade(grade);
    rodaAGrade(grade);
    moveu = movePraEsquerda(grade, score);
    rodaAGrade(grade);
    rodaAGrade(grade);

    return moveu;
}


int movePraCima(int grade[DIMENSAO][DIMENSAO], int *score){

    int moveu;

    rodaAGrade(grade);
    moveu = movePraEsquerda(grade, score);
    rodaAGrade(grade);
    rodaAGrade(grade);
    rodaAGrade(grade);

    return moveu;
}


int movePraBaixo(int grade[DIMENSAO][DIMENSAO], int *score){

    int moveu;

    rodaAGrade(grade);
    rodaAGrade(grade);
    rodaAGrade(grade);
    moveu = movePraEsquerda(grade, score);
    rodaAGrade(grade);

    return moveu;
}
#define CONNECT4_WIDTH 7
#define CONNECT4_HEIGHT 6
/* Connect Four Engine */

static uint64_t connect4_wins[CONNECT4_WIDTH * CONNECT4_HEIGHT][16];

/**
 * Fills out the bitboard tables. Must be called before any other
 * connect4 function.
 */
static void
connect4_startup(void)
{
    static int delta[] = {
        -1, -1, -1,  0, -1,  1, 0,  1, 0, -1, 1,  1, 1,  0, 1, -1,
    };
    for (int y = 0; y < CONNECT4_HEIGHT; y++) {
        for (int x = 0; x < CONNECT4_WIDTH; x++) {
            int i = 0;
            for (int d = 0; d < 8; d++) {
                for (int s = -3; s <= 0; s++) {
                    uint64_t mask = 0;
                    int valid = 1;
                    for (int p = s; p < s + 4; p++) {
                        int xx = x + delta[d * 2 + 0] * p;
                        int yy = y + delta[d * 2 + 1] * p;
                        int shift = yy * CONNECT4_WIDTH + xx;
                        if (xx < 0 || xx >= CONNECT4_WIDTH ||
                            yy < 0 || yy >= CONNECT4_HEIGHT)
                            valid = 0;
                        else
                            mask |= UINT64_C(1) << shift;
                    }
                    if (valid)
                        connect4_wins[y * CONNECT4_WIDTH + x][i++] = mask;
                }
            }
        }
    }
}

enum connect4_result {
    CONNECT4_RESULT_UNRESOLVED,
    CONNECT4_RESULT_DRAW,
    CONNECT4_RESULT_WIN,
};

static enum connect4_result
connect4_check(uint64_t who, uint64_t opponent, int position, uint64_t *how)
{
    for (int i = 0; i < 16; i++) {
        uint64_t mask = connect4_wins[position][i];
        if (mask && (mask & who) == mask) {
            *how = mask;
            return CONNECT4_RESULT_WIN;
        }
    }
    *how = 0;
    if ((who | opponent) == UINT64_C(0x3ffffffffff))
        return CONNECT4_RESULT_DRAW;
    return CONNECT4_RESULT_UNRESOLVED;
}

static int
connect4_valid(uint64_t taken, int play)
{
    uint64_t top = UINT64_C(1) << play;
    return play >= 0 && play < CONNECT4_WIDTH && !(top & taken) ? 1 : 0;
}

static int
connect4_drop(uint64_t taken, int play)
{
    int position = play;
    for (int i = 1; i < CONNECT4_HEIGHT; i++) {
        position += CONNECT4_WIDTH;
        uint64_t mask = UINT64_C(1) << position;
        if (mask & taken)
            return position - CONNECT4_WIDTH;
    }
    return position;
}
struct connect4_game {
    uint64_t state[2];
    uint64_t marker;
    int turn;
    int winner;
    unsigned nplays;
    int8_t plays[CONNECT4_WIDTH * CONNECT4_HEIGHT];
};

static void
connect4_game_init(struct connect4_game *g)
{
    g->state[0] = 0;
    g->state[1] = 0;
    g->marker = 0;
    g->turn = 0;
    g->winner = -1;
    g->nplays = 0;
}

static enum connect4_result
connect4_game_move(struct connect4_game *g, int play)
{
    g->plays[g->nplays++] = (int8_t)play;
    int position = connect4_drop(g->state[0] | g->state[1], play);
    g->state[g->turn] |= UINT64_C(1) << position;
    uint64_t who = g->state[g->turn];
    uint64_t opponent = g->state[!g->turn];
    switch (connect4_check(who, opponent, position, &g->marker)) {
        case CONNECT4_RESULT_UNRESOLVED:
            g->marker = UINT64_C(1) << position;
            g->turn = !g->turn;
            return CONNECT4_RESULT_UNRESOLVED;
        case CONNECT4_RESULT_DRAW:
            g->winner = 2;
            return CONNECT4_RESULT_DRAW;
        case CONNECT4_RESULT_WIN:
            g->winner = g->turn;
            return CONNECT4_RESULT_WIN;
    }
    abort();
}
#ifndef SUDOKU_H
#define SUDOKU_H

#include <stdlib.h>
#include <time.h>
#include <stdio.h>

#define BOARD_WIDTH 9
#define BOARD_HEIGTH 9

#define CHECK_VAL (1l*2l*3l*4l*5l*6l*7l*8l*9l)

#define BLOCK0 0
#define BLOCK1 1
#define BLOCK2 2
#define BLOCK3 3
#define BLOCK4 4
#define BLOCK5 5
#define BLOCK6 6
#define BLOCK7 7
#define BLOCK8 8

struct s_sudoku
{
	int board[BOARD_WIDTH][BOARD_HEIGTH];
};
typedef struct s_sudoku sudoku;

void insertNumber(sudoku *s, int row_index, int col_index, int number);
int getNumber(sudoku *s, int row_index, int col_index);
void fillBoard(sudoku *s);
void printBoard(sudoku *s);
int checkRow(sudoku *s, int row_index);
int checkCol(sudoku *s, int col_index);
int checkBlock(sudoku *s, int block_index);

#endif

void insertNumber(sudoku *s, int row_index, int col_index, int number)
{
	if(row_index < BOARD_HEIGTH && col_index < BOARD_WIDTH)
	{
		s->board[row_index][col_index] = number;
	}
}

int getNumber(sudoku *s, int row_index, int col_index)
{
	if(row_index < BOARD_HEIGTH && col_index < BOARD_WIDTH)
	{
		return s->board[row_index][col_index];
	}
	return 0;
}
int checkRow(sudoku *s, int row_index)
{
	int prod = 1l;
	int r = 0;
	for(int j = 0; j < BOARD_WIDTH; ++j)
	{
		prod *= getNumber(s, row_index, j);
	}
	prod == CHECK_VAL ? r = 1 : 0;
	return r;
}

int checkCol(sudoku *s, int col_index)
{
	int prod = 1l;
	int r = 0;
	for(int i = 0; i < BOARD_HEIGTH; ++i)
	{
		prod *= getNumber(s, i, col_index);
	}
	prod == CHECK_VAL ? r = 1 : 0;
	return r;
}

int checkBlock(sudoku *s, int block_index)
{
	int i0, j0;
	int prod = 1l;
	int r = 0;
	switch(block_index)
	{
		case BLOCK0: i0 = 0; j0 = 0; break;
		case BLOCK1: i0 = 0; j0 = 3; break;
		case BLOCK2: i0 = 0; j0 = 6; break;

		case BLOCK3: i0 = 3; j0 = 3; break;
		case BLOCK4: i0 = 3; j0 = 0; break;
		case BLOCK5: i0 = 3; j0 = 3; break;

		case BLOCK6: i0 = 6; j0 = 0; break;
		case BLOCK7: i0 = 6; j0 = 3; break;
		case BLOCK8: i0 = 6; j0 = 6; break;

		default: return 0;
	}

	for(int i = i0; i < i0+3; ++i)
	{
		for(int j = j0; j < j0+3; ++j)
		{
			prod *= getNumber(s, i, j);
		}
	}
	prod == CHECK_VAL ? r = 1 : 0;
	return r;
}
struct Rect {float posX,posY,sizeX,sizeY;};
int check_rect_rect_col(struct Rect *r1, struct Rect *r2) {
  float d1x = fabs(r1->posX - r2->posX);
  float d1y = fabs(r1->posY - r2->posY);
  return (d1x < (r1->sizeX + r2->sizeX) / 2.0f &&
          d1y < (r1->sizeY + r2->sizeY) / 2.0f);
}

