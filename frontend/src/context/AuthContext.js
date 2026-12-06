import React, { createContext, useContext, useState, useEffect, useCallback, useMemo } from 'react';
import {
  onAuthStateChanged,
  signInWithPopup,
  signInWithEmailAndPassword,
  createUserWithEmailAndPassword,
  sendPasswordResetEmail,
  signOut as firebaseSignOut,
} from 'firebase/auth';
import {
  doc,
  getDoc,
  setDoc,
  serverTimestamp,
  collection,
  query,
  where,
  getDocs,
  addDoc,
  limit,
  runTransaction,
} from 'firebase/firestore';
import { auth, googleProvider, db } from '../firebase';
import { Spinner, Center } from '@chakra-ui/react';
import axios from 'axios';
import { API_BASE_URL } from '../config';
import { resolveStoreContext } from '../utils/storeResolver';
import { isStorePublic } from '../utils/storeAccess';

const AuthContext = createContext();

export const useAuth = () => useContext(AuthContext);

export const AuthProvider = ({ children }) => {
  const [currentUser, setCurrentUser] = useState(null);
  const [userData, setUserData] = useState(null);
  const [loading, setLoading] = useState(true);
  const [storeConfig, setStoreConfig] = useState(null);
  const [storeConfigLoaded, setStoreConfigLoaded] = useState(false);
  const [buyerPoints, setBuyerPoints] = useState(null);
  const [selectedRedeemReward, setSelectedRedeemReward] = useState(null);

  const storeCtx = useMemo(() => resolveStoreContext(), []);

  const effectiveStoreHandle = useMemo(() => {
    const fromConfig = String(storeConfig?.storeHandle || '').trim().toLowerCase();
    if (fromConfig) return fromConfig;
    if (storeCtx.type === 'subdomain' && storeCtx.handle) {
      return String(storeCtx.handle).trim().toLowerCase();
    }
    return '';
  }, [storeConfig?.storeHandle, storeCtx]);

  // --- 0. FETCH PUBLIC STORE CONFIG ---
  useEffect(() => {
    const fetchStoreConfig = async () => {
      try {
        const storesRef = collection(db, 'stores');
        let snap = null;

        if (storeCtx.type === 'subdomain' && storeCtx.handle) {
          const handle = storeCtx.handle.toLowerCase();
          snap = await getDocs(query(storesRef, where('storeHandle', '==', handle), limit(1)));
        } else if (storeCtx.type === 'customDomain' && storeCtx.domain) {
          const domain = storeCtx.domain.toLowerCase();
          snap = await getDocs(query(storesRef, where('customDomain', '==', domain), limit(1)));
        }

        if (snap && !snap.empty) {
          const storeDoc = snap.docs[0];
          const data = storeDoc.data() || {};
          const resolvedHandle = String(data.storeHandle || storeCtx.handle || '').toLowerCase();
          setStoreConfig({
            id: storeDoc.id,
            uid: data.ownerUid || storeDoc.id,
            ...data,
            storeHandle: resolvedHandle,
          });

          if (resolvedHandle) {
            const visitKey = `visited_${resolvedHandle}_${new Date().toISOString().split('T')[0]}`;
            if (!sessionStorage.getItem(visitKey)) {
              axios
                .post(`${API_BASE_URL}/api/analytics/visit`, { storeHandle: resolvedHandle })
                .catch(() => {});
              sessionStorage.setItem(visitKey, 'true');
            }
          }
        }
      } catch (error) {
        console.error('Error fetching store config:', error);
      } finally {
        setStoreConfigLoaded(true);
      }
    };

    fetchStoreConfig();
  }, [storeCtx]);

  // --- 1. AUTH PRIMITIVES ---
  const googleLogin = async () => {
    const result = await signInWithPopup(auth, googleProvider);
    return result.user;
  };

  const emailLogin = async (email, password) => {
    const userCredential = await signInWithEmailAndPassword(auth, email, password);
    return userCredential.user;
  };

  const emailSignup = async (email, password) => {
    const userCredential = await createUserWithEmailAndPassword(auth, email, password);
    return userCredential.user;
  };

  const resetPassword = async (email) => {
    await sendPasswordResetEmail(auth, email);
  };

  // --- 2. CHECK PROFILE STATUS ---
  const getUserProfile = useCallback(
    async (uid) => {
      if (!uid) return null;
      const docRef = doc(db, 'users', uid);
      const docSnap = await getDoc(docRef);
      if (!docSnap.exists()) return null;

      const profile = { ...docSnap.data() };
      if (effectiveStoreHandle && !isStorePublic(storeConfig)) {
        try {
          const accessReqRef = doc(db, 'store_access_requests', `${uid}_${effectiveStoreHandle}`);
          const accessReqSnap = await getDoc(accessReqRef);
          profile.status = accessReqSnap.exists() ? accessReqSnap.data().status : undefined;
        } catch (err) {
          console.warn('Unable to read store access status:', err?.code || err?.message);
          profile.status = undefined;
        }
      }

      return profile;
    },
    [effectiveStoreHandle, storeConfig]
  );

  // --- 3. SAVE NEW PROFILE & REQUEST ACCESS ---
  const saveUserProfile = async (uid, details) => {
    const userRef = doc(db, 'users', uid);
    const existingSnap = await getDoc(userRef);
    const payload = {
      uid,
      email: details.email,
      displayName: details.name,
      photoURL: details.photoURL || '',
      phoneNumber: details.phone || '',
      gstPan: details.gstPan || '',
      businessName: details.businessName || '',
      address: details.address || '',
      cardPhotoUrl: details.cardPhotoUrl || '',
    };
    if (!existingSnap.exists()) {
      payload.userType = 'buyer';
      payload.createdAt = serverTimestamp();
    }

    await setDoc(userRef, payload, { merge: true });

    if (effectiveStoreHandle && !isStorePublic(storeConfig)) {
      const accessReqRef = doc(db, 'store_access_requests', `${uid}_${effectiveStoreHandle}`);
      const existingReq = await getDoc(accessReqRef).catch(() => null);
      if (!existingReq || !existingReq.exists()) {
        await setDoc(accessReqRef, {
          buyerUid: uid,
          storeHandle: effectiveStoreHandle,
          status: 'pending',
          buyerName: details.name,
          buyerEmail: details.email,
          buyerPhone: details.phone || '',
          buyerGst: details.gstPan || '',
          buyerBusinessName: details.businessName || '',
          buyerAddress: details.address || '',
          buyerCardPhotoUrl: details.cardPhotoUrl || '',
          createdAt: serverTimestamp(),
        });
      }
    }

    if (auth.currentUser && effectiveStoreHandle) {
      auth.currentUser
        .getIdToken()
        .then((token) =>
          axios.post(
            `${API_BASE_URL}/api/notify-signup`,
            {
              userName: details.name,
              userEmail: details.email,
              storeHandle: effectiveStoreHandle,
            },
            { headers: { Authorization: `Bearer ${token}` } }
          )
        )
        .catch(() => {});
    }

    const updatedProfile = await getUserProfile(uid);
    setUserData(updatedProfile);
  };

  // --- 3.5. UPDATE PROFILE (Preserving store_access_requests status) ---
  const updateUserProfile = async (uid, updates) => {
    const userRef = doc(db, 'users', uid);
    await setDoc(userRef, updates, { merge: true });
    const refreshed = await getUserProfile(uid);
    setUserData(refreshed);
  };

  // --- 4. SIGN OUT ---
  const signOut = async () => {
    try {
      const storeKey = effectiveStoreHandle || 'default';
      const uid = currentUser?.uid || 'guest';
      localStorage.removeItem(`selected_redeem_reward_${storeKey}_${uid}`);
      await firebaseSignOut(auth);
      setCurrentUser(null);
      setUserData(null);
      setSelectedRedeemReward(null);
    } catch (error) {
      console.error('Sign Out Error:', error);
    }
  };

  const selectRedeemReward = (reward) => {
    setSelectedRedeemReward(reward || null);
    try {
      const storeKey = effectiveStoreHandle || 'default';
      const uid = currentUser?.uid || 'guest';
      const rewardKey = `selected_redeem_reward_${storeKey}_${uid}`;
      if (reward) {
        localStorage.setItem(rewardKey, JSON.stringify(reward));
      } else {
        localStorage.removeItem(rewardKey);
      }
    } catch (err) {
      console.error('Failed to persist selected reward:', err);
    }
  };

  const clearRedeemReward = () => {
    setSelectedRedeemReward(null);
    try {
      const storeKey = effectiveStoreHandle || 'default';
      const uid = currentUser?.uid || 'guest';
      localStorage.removeItem(`selected_redeem_reward_${storeKey}_${uid}`);
    } catch (err) {
      console.error('Failed to clear selected reward:', err);
    }
  };

  const fetchBuyerPoints = useCallback(
    async (uid) => {
      if (!effectiveStoreHandle || !uid) return;
      try {
        const pointsRef = doc(db, 'buyer_points', `${uid}__${effectiveStoreHandle}`);
        const pointsSnap = await getDoc(pointsRef);
        if (pointsSnap.exists()) {
          setBuyerPoints(pointsSnap.data());
        } else {
          setBuyerPoints({ points: 0, totalEarned: 0, totalRedeemed: 0, transactions: [] });
        }
      } catch (err) {
        console.error('Error fetching buyer points:', err);
        setBuyerPoints({ points: 0, totalEarned: 0, totalRedeemed: 0, transactions: [] });
      }
    },
    [effectiveStoreHandle]
  );

  const createCustomRewardClaim = async (reward) => {
    if (!currentUser) throw new Error('Please sign in to claim rewards.');
    if (!effectiveStoreHandle) throw new Error('Store context missing. Please open a store URL.');

    const pointsRequired = Number(reward?.pointsCost || 0);
    if (pointsRequired <= 0) throw new Error('Invalid reward points requirement.');

    const pendingClaimsQuery = query(
      collection(db, 'reward_claim_requests'),
      where('buyerUid', '==', currentUser.uid),
      where('storeHandle', '==', effectiveStoreHandle),
      where('rewardId', '==', reward.id),
      where('status', '==', 'pending'),
      limit(1)
    );
    const pendingSnap = await getDocs(pendingClaimsQuery);
    if (!pendingSnap.empty) {
      throw new Error('You already have a pending claim for this reward.');
    }

    await addDoc(collection(db, 'reward_claim_requests'), {
      buyerUid: currentUser.uid,
      buyerName: userData?.displayName || currentUser.displayName || '',
      buyerEmail: userData?.email || currentUser.email || '',
      rewardId: reward.id,
      rewardTitle: reward.title || 'Custom Reward',
      rewardType: reward.type || 'custom',
      rewardValue: Number(reward.value || 0),
      pointsCost: pointsRequired,
      pointsDeductedAtRequest: false,
      status: 'pending',
      storeHandle: effectiveStoreHandle,
      sellerUid: reward.sellerUid || storeConfig?.uid || '',
      createdAt: serverTimestamp(),
    });

    await fetchBuyerPoints(currentUser.uid);
    return true;
  };

  const cancelCustomRewardClaim = async (claimDocId) => {
    if (!currentUser) throw new Error('Please sign in to manage reward requests.');
    if (!claimDocId) throw new Error('Missing claim id.');
    if (!effectiveStoreHandle) throw new Error('Store context missing. Please open a store URL.');

    const claimRef = doc(db, 'reward_claim_requests', claimDocId);
    await runTransaction(db, async (transaction) => {
      const claimSnap = await transaction.get(claimRef);
      if (!claimSnap.exists()) throw new Error('Reward request not found.');

      const claimData = claimSnap.data() || {};
      if ((claimData.buyerUid || '') !== currentUser.uid) {
        throw new Error('You are not allowed to cancel this request.');
      }
      if (String(claimData.storeHandle || '').toLowerCase() !== effectiveStoreHandle) {
        throw new Error('Request does not belong to this store.');
      }
      if (String(claimData.status || '').toLowerCase() !== 'pending') {
        throw new Error('Only pending requests can be cancelled.');
      }

      transaction.update(claimRef, {
        status: 'cancelled',
        updatedAt: serverTimestamp(),
      });
    });

    await fetchBuyerPoints(currentUser.uid);
    return true;
  };

  const fetchCustomRewardClaimStatusMap = useCallback(async () => {
    if (!currentUser || !effectiveStoreHandle) return {};

    const claimsQuery = query(
      collection(db, 'reward_claim_requests'),
      where('buyerUid', '==', currentUser.uid),
      where('storeHandle', '==', effectiveStoreHandle)
    );
    const snap = await getDocs(claimsQuery);
    const statusByRewardId = {};

    snap.docs.forEach((d) => {
      const data = d.data() || {};
      if (!data.rewardId) return;
      const createdAt = data.createdAt?.toMillis ? data.createdAt.toMillis() : 0;
      const existing = statusByRewardId[data.rewardId];
      if (existing && (existing.createdAt || 0) > createdAt) return;

      statusByRewardId[data.rewardId] = {
        status: data.status || 'pending',
        docId: d.id,
        createdAt,
      };
    });

    return statusByRewardId;
  }, [currentUser, effectiveStoreHandle]);

  // --- 6. AUTH LISTENER ---
  const isStorePublicMode = isStorePublic(storeConfig);
  useEffect(() => {
    if (!storeConfigLoaded) return undefined;

    const unsubscribe = onAuthStateChanged(auth, async (userAuth) => {
      try {
        if (userAuth) {
          setCurrentUser(userAuth);
          let profile = await getUserProfile(userAuth.uid);
          // Auto-create minimal buyer doc on public stores so payment API auth never 403s
          if (!profile && isStorePublicMode) {
            try {
              await setDoc(
                doc(db, 'users', userAuth.uid),
                {
                  uid: userAuth.uid,
                  email: userAuth.email || '',
                  displayName: userAuth.displayName || '',
                  photoURL: userAuth.photoURL || '',
                  userType: 'buyer',
                  createdAt: serverTimestamp(),
                },
                { merge: true }
              );
              profile = await getUserProfile(userAuth.uid);
            } catch (err) {
              console.error('Failed to auto-provision public buyer profile:', err);
            }
          }
          setUserData(profile);
          fetchBuyerPoints(userAuth.uid);
        } else {
          setCurrentUser(null);
          setUserData(null);
          setBuyerPoints(null);
        }
      } catch (err) {
        console.error('Auth state hydration error:', err);
        setUserData(null);
      } finally {
        setLoading(false);
      }
    });

    return unsubscribe;
  }, [storeConfigLoaded, isStorePublicMode, getUserProfile, fetchBuyerPoints]);

  useEffect(() => {
    try {
      const storeKey = effectiveStoreHandle || 'default';
      const uid = currentUser?.uid || 'guest';
      const savedReward = localStorage.getItem(`selected_redeem_reward_${storeKey}_${uid}`);
      setSelectedRedeemReward(savedReward ? JSON.parse(savedReward) : null);
    } catch (err) {
      console.error('Failed to load selected reward:', err);
      setSelectedRedeemReward(null);
    }
  }, [currentUser?.uid, effectiveStoreHandle]);

  const value = {
    currentUser,
    userData,
    storeConfig,
    storeConfigLoaded,
    effectiveStoreHandle,
    googleLogin,
    emailLogin,
    emailSignup,
    resetPassword,
    getUserProfile,
    saveUserProfile,
    updateUserProfile,
    signOut,
    buyerPoints,
    fetchBuyerPoints,
    selectedRedeemReward,
    selectRedeemReward,
    clearRedeemReward,
    createCustomRewardClaim,
    cancelCustomRewardClaim,
    fetchCustomRewardClaimStatusMap,
  };

  if (loading || !storeConfigLoaded) {
    return (
      <Center height="100vh">
        <Spinner size="xl" color="teal.500" />
      </Center>
    );
  }

  return <AuthContext.Provider value={value}>{children}</AuthContext.Provider>;
};
