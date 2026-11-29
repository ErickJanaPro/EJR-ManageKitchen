-- Dev 1 : F4 Finances - prix unitaire de l'ingrédient FIGÉ au moment du mouvement de stock.
-- Les mouvements antérieurs (NULL) sont valorisés au prix actuel de l'ingrédient.
ALTER TABLE stock_movement ADD COLUMN unit_price NUMERIC(10, 2);
