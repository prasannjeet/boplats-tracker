export interface ObjectType {
  typeId: string;
  displayName: string | null;
  description: string | null;
  minPrice: number | null;
  maxPrice: number | null;
  minRooms: number | null;
  maxRooms: number | null;
  minSize: number | null;
  maxSize: number | null;
  // Upstream always reports 0 here. Do not display it: count active listings
  // per type from the loaded houses instead (useHouses().countByType).
  numberOfMarketObjects: number | null;
  lastSyncedAt: string | null;
}
