import { createSlice } from '@reduxjs/toolkit';
import { resetMatch } from './match';
import type { PayloadAction } from '@reduxjs/toolkit'

const initialCostState = {
  usedCost: 0,
  maxCost: 0
};

const costSlice = createSlice({
  name: 'cost',
  initialState: initialCostState,
  reducers: {
    reset() {
      return initialCostState
    },
    set(state, action: PayloadAction<number>) {
      state.maxCost -= state.usedCost;
      state.maxCost += action.payload;
      state.usedCost = 0;

      console.log('usedCost',state.usedCost)
      console.log('maxCost',state.maxCost)
    },
    add(state, action: PayloadAction<number>) {
      state.usedCost += action.payload;
    },
    sub(state, action: PayloadAction<number>) {
      state.usedCost -= action.payload;
    },
  },
  extraReducers: (builder) => {
    builder.addCase(resetMatch, () => initialCostState);
  },
});

export const costActions = costSlice.actions;
// export const { set, add, sub } = costSlice.actions;
export default costSlice.reducer;