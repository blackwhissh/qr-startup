# Optional · Cookable portions from stock

**Status:** Saved for later. Do not build until this is explicitly selected.  
**Depends on:** approved recipe quantities and a stock balance. Recipe margins and supplier invoice lines are the starting point once those features are in the product.

## What it would do

For each dish, show how many portions can still be cooked from the ingredients on hand.

The count is the smallest whole number across the recipe: on-hand quantity divided by the amount that dish uses. If flour is 2 kg and the recipe needs 500 g, that dish can be made 4 times, unless another ingredient runs out first.

A missing recipe quantity or an uncounted ingredient hides the number. Shared ingredients matter: cooking one dish reduces what the other dishes can still use.

## What exists today

- Sold-out is a manual staff switch.
- A handover note can say that stock is low. It does not store a quantity.
- Recipe lines, where present, store ingredient amounts for margin estimates only.
- Supplier invoice lines, where present, store what was bought and the unit cost. They are not a running stock balance.

## Limits for a first version

- The owner records on-hand quantities. Invoice import alone does not know what is left.
- Sales reduce stock automatically only after a till connection exists.
- The guest menu stays unchanged until staff mark an item sold out. This count is an owner and kitchen aid.

## Acceptance sketch, when selected

- An approved recipe and counted stock produce a whole-portion count for that dish.
- The limiting ingredient is the one with the fewest remaining portions.
- An unknown quantity hides the count.
- One location cannot see or change another location's stock.
